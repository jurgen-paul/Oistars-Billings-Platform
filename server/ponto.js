// Ponto Connect API client (https://api.myponto.com) with OAuth2 client_credentials token caching.
// Credentials (PONTO_CLIENT_ID, PONTO_CLIENT_SECRET) stay strictly server-side in process.env.

const PONTO_BASE = "https://api.myponto.com";
const REQUEST_TIMEOUT_MS = 15_000;
const TOKEN_REFRESH_BUFFER_MS = 60_000;
const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const CURSOR_PATTERN = /^[A-Za-z0-9._~=-]{1,256}$/;
const ALLOWED_SYNC_SUBTYPES = new Set(["accountDetails", "accountTransactions"]);

class PontoError extends Error {
  constructor(message, statusCode = 502, code = "ponto_error") {
    super(message);
    this.name = "PontoError";
    this.statusCode = statusCode;
    this.code = code;
  }
}

function getCredentials() {
  const clientId = (process.env.PONTO_CLIENT_ID || "").trim();
  const clientSecret = (process.env.PONTO_CLIENT_SECRET || "").trim();
  const isPlaceholder = (val) => !val || /^your_/i.test(val) || val.endsWith("...");
  if (isPlaceholder(clientId) || isPlaceholder(clientSecret)) {
    return null;
  }
  return { clientId, clientSecret };
}

function isPontoConfigured() {
  return getCredentials() !== null;
}

// Convert decimal amount (number or string) to exact signed integer minor units (cents).
function toMinor(value) {
  if (value === null || value === undefined) return null;
  if (typeof value === "number") {
    return Number.isFinite(value) ? Math.round(value * 100) : null;
  }
  if (typeof value === "string") {
    const trimmed = value.trim();
    if (!/^-?\d+(?:\.\d+)?$/.test(trimmed)) return null;
    const negative = trimmed.startsWith("-");
    const unsigned = negative ? trimmed.slice(1) : trimmed;
    const [wholePart, fracPart = ""] = unsigned.split(".");
    const whole = Number.parseInt(wholePart, 10);
    if (!Number.isSafeInteger(whole)) return null;
    const padded = `${fracPart}000`;
    const cents = Number.parseInt(padded.slice(0, 2), 10);
    const roundDigit = Number.parseInt(padded[2], 10);
    let minor = whole * 100 + cents + (roundDigit >= 5 ? 1 : 0);
    if (negative && minor !== 0) minor = -minor;
    return Number.isSafeInteger(minor) ? minor : null;
  }
  return null;
}

function maskLast4(raw) {
  if (raw === null || raw === undefined) return "";
  const cleaned = String(raw).replace(/\s+/g, "");
  return cleaned.length >= 4 ? cleaned.slice(-4) : cleaned;
}

function sanitizeText(raw, maxLength = 240) {
  if (typeof raw !== "string") return null;
  const trimmed = raw.trim();
  return trimmed ? trimmed.slice(0, maxLength) : null;
}

function assertUuid(value, label) {
  if (typeof value !== "string" || !UUID_PATTERN.test(value.trim())) {
    throw new PontoError(`Invalid Ponto ${label}.`, 400, "invalid_id");
  }
  return value.trim();
}

let cachedToken = null;
let inflightTokenPromise = null;

function clearTokenCache() {
  cachedToken = null;
}

async function getAccessToken({ forceRefresh = false } = {}) {
  const creds = getCredentials();
  if (!creds) {
    throw new PontoError(
      "Ponto is not configured on the server. Set PONTO_CLIENT_ID and PONTO_CLIENT_SECRET in server/.env.",
      503,
      "not_configured"
    );
  }

  if (!forceRefresh && cachedToken && Date.now() < cachedToken.expiresAt) {
    return cachedToken.token;
  }

  if (inflightTokenPromise) {
    return inflightTokenPromise;
  }

  inflightTokenPromise = (async () => {
    const basicAuth = Buffer.from(`${creds.clientId}:${creds.clientSecret}`).toString("base64");
    let res;
    try {
      res = await fetch(`${PONTO_BASE}/oauth2/token`, {
        method: "POST",
        headers: {
          Authorization: `Basic ${basicAuth}`,
          "Content-Type": "application/x-www-form-urlencoded",
          Accept: "application/json",
        },
        body: "grant_type=client_credentials",
        signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
      });
    } catch {
      throw new PontoError("Unable to reach Ponto authentication service.", 502, "network_error");
    }

    if (!res.ok) {
      const status = res.status === 401 || res.status === 403 ? 502 : res.status;
      throw new PontoError(
        res.status === 401 || res.status === 403
          ? "Ponto rejected the server client credentials. Verify PONTO_CLIENT_ID and PONTO_CLIENT_SECRET."
          : `Ponto authentication failed (HTTP ${res.status}).`,
        status,
        "auth_failed"
      );
    }

    let payload;
    try {
      payload = await res.json();
    } catch {
      throw new PontoError("Ponto returned an invalid token response.", 502, "invalid_response");
    }

    const token = typeof payload?.access_token === "string" ? payload.access_token : "";
    const expiresInSec = typeof payload?.expires_in === "number" ? payload.expires_in : 300;
    if (!token) {
      throw new PontoError("Ponto returned an empty access token.", 502, "invalid_response");
    }

    const ttlMs = Math.max(expiresInSec * 1000 - TOKEN_REFRESH_BUFFER_MS, 30_000);
    cachedToken = { token, expiresAt: Date.now() + ttlMs };
    return token;
  })().finally(() => {
    inflightTokenPromise = null;
  });

  return inflightTokenPromise;
}

function mapPontoHttpError(status, bodyJson) {
  const firstErr = Array.isArray(bodyJson?.errors) ? bodyJson.errors[0] : null;
  const code = typeof firstErr?.code === "string" ? firstErr.code : "ponto_api_error";
  const detail = typeof firstErr?.detail === "string" ? sanitizeText(firstErr.detail, 180) : null;

  if (status === 401) {
    return new PontoError("Ponto access token expired or was rejected.", 502, "token_rejected");
  }
  if (status === 403) {
    return new PontoError(
      "Ponto denied access to this resource. Check account consent in your Ponto dashboard.",
      403,
      code
    );
  }
  if (status === 404) {
    return new PontoError("Ponto resource was not found.", 404, code);
  }
  if (status === 429) {
    return new PontoError("Ponto rate limit reached. Wait a moment and retry.", 429, "rate_limited");
  }
  if (detail && !/iban|secret|token|authorization/i.test(detail)) {
    return new PontoError(detail, status >= 400 && status < 600 ? status : 502, code);
  }
  return new PontoError(`Ponto API request failed (HTTP ${status}).`, 502, code);
}

async function pontoRequest(pathWithQuery, { method = "GET", body = undefined } = {}, isRetry = false) {
  const token = await getAccessToken({ forceRefresh: isRetry });
  const headers = {
    Authorization: `Bearer ${token}`,
    Accept: "application/vnd.api+json",
  };
  let serializedBody;
  if (body !== undefined) {
    headers["Content-Type"] = "application/vnd.api+json";
    serializedBody = JSON.stringify(body);
  }

  let res;
  try {
    res = await fetch(`${PONTO_BASE}${pathWithQuery}`, {
      method,
      headers,
      body: serializedBody,
      signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
    });
  } catch {
    throw new PontoError("Unable to reach Ponto API right now.", 502, "network_error");
  }

  if (res.status === 401 && !isRetry) {
    clearTokenCache();
    return pontoRequest(pathWithQuery, { method, body }, true);
  }

  let json = null;
  const text = await res.text();
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }

  if (!res.ok) {
    throw mapPontoHttpError(res.status, json);
  }
  return json || {};
}

function mapAccount(item) {
  const a = item?.attributes || {};
  return {
    id: typeof item?.id === "string" ? item.id : "",
    name: sanitizeText(a.description, 120) || sanitizeText(a.product, 120),
    holderName: sanitizeText(a.holderName, 120),
    product: sanitizeText(a.product, 120),
    subtype: sanitizeText(a.subtype, 64),
    ibanLast4: maskLast4(a.reference),
    referenceType: sanitizeText(a.referenceType, 32) || "IBAN",
    currency: (sanitizeText(a.currency, 8) || "EUR").toUpperCase(),
    currentMinor: toMinor(a.currentBalance),
    availableMinor: toMinor(a.availableBalance),
    synchronizedAt: sanitizeText(a.synchronizedAt, 64),
    authorizationExpiresAt: sanitizeText(a.authorizationExpirationExpectedAt, 64),
    deprecated: Boolean(a.deprecated),
  };
}

function mapTransaction(item) {
  const a = item?.attributes || {};
  return {
    id: typeof item?.id === "string" ? item.id : "",
    amountMinor: toMinor(a.amount) ?? 0,
    currency: (sanitizeText(a.currency, 8) || "EUR").toUpperCase(),
    description: sanitizeText(a.description, 240),
    remittanceInformation: sanitizeText(a.remittanceInformation, 240),
    remittanceInformationType: sanitizeText(a.remittanceInformationType, 48),
    counterpartName: sanitizeText(a.counterpartName, 140),
    counterpartIbanLast4: maskLast4(a.counterpartReference),
    executionDate: sanitizeText(a.executionDate, 64),
    valueDate: sanitizeText(a.valueDate, 64),
    purposeCode: sanitizeText(a.purposeCode, 32),
    bankTransactionCode: sanitizeText(a.bankTransactionCode, 64),
    feeMinor: toMinor(a.fee),
    internalReference: sanitizeText(a.internalReference, 120),
  };
}

function mapSynchronization(data) {
  const a = data?.attributes || {};
  const errors = Array.isArray(a.errors)
    ? a.errors.slice(0, 5).map((e) => ({
        code: sanitizeText(e?.code, 64) || "sync_error",
        detail: sanitizeText(e?.detail, 160),
      }))
    : [];
  return {
    id: typeof data?.id === "string" ? data.id : "",
    status: sanitizeText(a.status, 32) || "pending",
    resourceType: sanitizeText(a.resourceType, 32) || "account",
    resourceId: sanitizeText(a.resourceId, 64) || "",
    subtype: sanitizeText(a.subtype, 48) || "accountTransactions",
    createdAt: sanitizeText(a.createdAt, 64),
    updatedAt: sanitizeText(a.updatedAt, 64),
    errors,
  };
}

async function listAccounts() {
  const payload = await pontoRequest("/accounts");
  const list = Array.isArray(payload?.data) ? payload.data : [];
  return list.map(mapAccount).filter((a) => a.id);
}

async function listTransactions(accountId, { limit = 50, after = null } = {}) {
  const validId = assertUuid(accountId, "account ID");
  const numericLimit = Number.parseInt(String(limit), 10);
  const safeLimit = Number.isFinite(numericLimit) ? Math.min(Math.max(numericLimit, 1), 100) : 50;

  const params = new URLSearchParams();
  params.set("page[limit]", String(safeLimit));
  if (after !== null && after !== undefined && String(after).trim() !== "") {
    const trimmedCursor = String(after).trim();
    if (!CURSOR_PATTERN.test(trimmedCursor)) {
      throw new PontoError("Invalid pagination cursor.", 400, "invalid_cursor");
    }
    params.set("page[after]", trimmedCursor);
  }

  const payload = await pontoRequest(`/accounts/${encodeURIComponent(validId)}/transactions?${params.toString()}`);
  const list = Array.isArray(payload?.data) ? payload.data : [];
  const nextCursor =
    typeof payload?.meta?.paging?.after === "string" && payload.meta.paging.after.trim()
      ? payload.meta.paging.after.trim()
      : null;

  return {
    accountId: validId,
    transactions: list.map(mapTransaction).filter((t) => t.id),
    nextCursor,
    hasMore: Boolean(nextCursor),
  };
}

async function triggerSynchronization(accountId, subtype = "accountTransactions") {
  const validId = assertUuid(accountId, "account ID");
  const normalizedSubtype = typeof subtype === "string" ? subtype.trim() : "accountTransactions";
  if (!ALLOWED_SYNC_SUBTYPES.has(normalizedSubtype)) {
    throw new PontoError(
      "Invalid synchronization subtype. Use 'accountDetails' or 'accountTransactions'.",
      400,
      "invalid_subtype"
    );
  }

  const payload = await pontoRequest("/synchronizations", {
    method: "POST",
    body: {
      data: {
        type: "synchronization",
        attributes: {
          resourceType: "account",
          resourceId: validId,
          subtype: normalizedSubtype,
        },
      },
    },
  });
  return mapSynchronization(payload?.data);
}

async function getSynchronization(syncId) {
  const validSyncId = assertUuid(syncId, "synchronization ID");
  const payload = await pontoRequest(`/synchronizations/${encodeURIComponent(validSyncId)}`);
  return mapSynchronization(payload?.data);
}

async function getPontoStatus() {
  if (!isPontoConfigured()) {
    return {
      configured: false,
      ok: false,
      accountCount: 0,
      lastSynchronizedAt: null,
      error: "Set PONTO_CLIENT_ID and PONTO_CLIENT_SECRET in server/.env to enable Ponto Connect.",
    };
  }
  try {
    const accounts = await listAccounts();
    const latestSync = accounts
      .map((a) => a.synchronizedAt)
      .filter(Boolean)
      .sort()
      .pop() || null;
    return {
      configured: true,
      ok: true,
      accountCount: accounts.length,
      lastSynchronizedAt: latestSync,
      error: null,
    };
  } catch (err) {
    return {
      configured: true,
      ok: false,
      accountCount: 0,
      lastSynchronizedAt: null,
      error: err instanceof PontoError ? err.message : "Unable to reach Ponto Connect right now.",
    };
  }
}

module.exports = {
  PontoError,
  isPontoConfigured,
  toMinor,
  listAccounts,
  listTransactions,
  triggerSynchronization,
  getSynchronization,
  getPontoStatus,
  clearTokenCache,
};
