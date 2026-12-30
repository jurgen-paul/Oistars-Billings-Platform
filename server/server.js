require("dotenv").config();

const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const express = require("express");
const Stripe = require("stripe");

const STRIPE_API_VERSION = "2026-12-16.endive";
const SESSION_ID_PATTERN = /^cs_(test|live)_[A-Za-z0-9]+$/;
const ACCOUNT_ID_PATTERN = /^acct_[A-Za-z0-9]+$/;
const COUNTRY_CODE_PATTERN = /^[A-Z]{2}$/;
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const ALLOWED_CURRENCIES = new Set(["eur", "usd", "gbp", "chf", "sek", "nok", "dkk", "pln"]);
const INTERVALS = {
  biweekly: { interval: "week", interval_count: 2 },
  monthly: { interval: "month", interval_count: 1 },
  quarterly: { interval: "month", interval_count: 3 },
  annual: { interval: "year", interval_count: 1 },
};
const TOKEN_PATTERN = /^[a-f0-9]{48}$/;
const INVOICE_STATE_FILE = process.env.INVOICE_STATE_FILE || path.join(__dirname, ".invoices.json");
const ALLOWED_PAYOUT_COUNTRIES = new Set([
  "US", "GB", "CA", "DE", "FR", "NL", "IE", "ES", "IT", "BE",
  "AT", "PT", "FI", "LU", "CH", "SE", "NO", "DK", "PL", "AU", "SG", "JP",
]);
const IBAN_DEFAULT_CURRENCIES = {
  DE: "EUR", FR: "EUR", NL: "EUR", IE: "EUR", ES: "EUR", IT: "EUR",
  BE: "EUR", AT: "EUR", PT: "EUR", FI: "EUR", LU: "EUR", GR: "EUR",
  CY: "EUR", EE: "EUR", LT: "EUR", LV: "EUR", MT: "EUR", SI: "EUR", SK: "EUR",
  GB: "GBP", CH: "CHF", SE: "SEK", NO: "NOK", DK: "DKK", PL: "PLN",
};
const ALLOWED_IBAN_CURRENCIES = new Set(["EUR", "GBP", "CHF", "SEK", "NOK", "DKK", "PLN"]);
const IBAN_FORMAT_PATTERN = /^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$/;
const ALLOWED_HOLDER_TYPES = new Set(["company", "individual"]);
const PLACEHOLDER_RETURN_ORIGIN = "https://example.com";
const PAYOUT_STATE_FILE = path.join(__dirname, ".payout-account.json");
const DEFAULT_OWNER_EMAIL = (process.env.STRIPE_OWNER_EMAIL || "").trim();
const DEFAULT_COMPANY_NAME = (process.env.STRIPE_COMPANY_NAME || "OISTARS").trim();

const app = express();
const port = Number.parseInt(process.env.PORT || "4242", 10);

let cachedConnectedAccountId = null;

function readConnectedAccountId() {
  const envAccountId = (process.env.STRIPE_CONNECTED_ACCOUNT_ID || "").trim();
  if (ACCOUNT_ID_PATTERN.test(envAccountId)) {
    return envAccountId;
  }
  if (cachedConnectedAccountId && ACCOUNT_ID_PATTERN.test(cachedConnectedAccountId)) {
    return cachedConnectedAccountId;
  }
  try {
    if (fs.existsSync(PAYOUT_STATE_FILE)) {
      const parsed = JSON.parse(fs.readFileSync(PAYOUT_STATE_FILE, "utf8"));
      if (typeof parsed?.accountId === "string" && ACCOUNT_ID_PATTERN.test(parsed.accountId)) {
        cachedConnectedAccountId = parsed.accountId;
        return cachedConnectedAccountId;
      }
    }
  } catch {
    console.warn("Unable to read local payout account state file.");
  }
  return null;
}

function saveConnectedAccountId(accountId) {
  if (!ACCOUNT_ID_PATTERN.test(accountId)) {
    return;
  }
  cachedConnectedAccountId = accountId;
  try {
    // Stores only the non-sensitive Stripe account ID (acct_...).
    // Replace with your production database before deploying to multiple instances.
    fs.writeFileSync(PAYOUT_STATE_FILE, JSON.stringify({ accountId }, null, 2), { mode: 0o600 });
  } catch {
    console.warn("Unable to persist local payout account state file.");
  }
}

function normalizeIban(raw) {
  if (typeof raw !== "string") return "";
  return raw.replace(/\s+/g, "").toUpperCase();
}

function isValidIban(iban) {
  if (!IBAN_FORMAT_PATTERN.test(iban)) return false;
  const rearranged = iban.slice(4) + iban.slice(0, 4);
  let remainder = 0;
  for (let i = 0; i < rearranged.length; i++) {
    const ch = rearranged.charCodeAt(i);
    if (ch >= 48 && ch <= 57) {
      remainder = (remainder * 10 + (ch - 48)) % 97;
    } else if (ch >= 65 && ch <= 90) {
      const value = ch - 55; // A=10 .. Z=35
      remainder = (remainder * 10 + Math.floor(value / 10)) % 97;
      remainder = (remainder * 10 + (value % 10)) % 97;
    } else {
      return false;
    }
  }
  return remainder === 1;
}

function summarizeExternalAccount(account) {
  const list = account?.external_accounts?.data;
  if (!Array.isArray(list) || list.length === 0) {
    return null;
  }
  const preferred = list.find((item) => item.default_for_currency) || list[0];
  if (preferred.object === "bank_account") {
    const country = (preferred.country || "").toUpperCase() || null;
    return {
      type: "bank_account",
      label: preferred.bank_name || (country && IBAN_DEFAULT_CURRENCIES[country] ? "IBAN Bank Account" : "Bank Account"),
      last4: preferred.last4 || null,
      country,
      currency: (preferred.currency || "usd").toUpperCase(),
      default_for_currency: Boolean(preferred.default_for_currency),
      is_iban: Boolean(country && IBAN_DEFAULT_CURRENCIES[country]),
    };
  }
  if (preferred.object === "card") {
    return {
      type: "card",
      label: preferred.brand || "Debit Card",
      last4: preferred.last4 || null,
      currency: (preferred.currency || "usd").toUpperCase(),
      default_for_currency: Boolean(preferred.default_for_currency),
    };
  }
  return null;
}

function getStripeClient() {
  const secretKey = process.env.STRIPE_SECRET_KEY;
  if (!secretKey || secretKey === "sk_test_...") {
    return null;
  }
  return new Stripe(secretKey, { apiVersion: STRIPE_API_VERSION });
}

function getValidatedDomain() {
  const rawDomain = (process.env.DOMAIN || "").trim();
  if (!rawDomain) {
    return PLACEHOLDER_RETURN_ORIGIN;
  }
  try {
    const parsed = new URL(rawDomain);
    if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
      return PLACEHOLDER_RETURN_ORIGIN;
    }
    return parsed.origin;
  } catch {
    return PLACEHOLDER_RETURN_ORIGIN;
  }
}

function sanitizeMetadataValue(value, maxLength = 100) {
  if (typeof value !== "string" && typeof value !== "number") {
    return undefined;
  }
  const normalized = String(value).trim();
  if (!normalized) {
    return undefined;
  }
  return normalized.slice(0, maxLength);
}

// Invoices registered by the business. Amounts are only ever read from here.
// A JSON file suits ONE server instance with a persistent disk; use a database beyond that.
// A corrupt file stops the server on purpose, so paid records are never overwritten.
const invoices = fs.existsSync(INVOICE_STATE_FILE)
  ? JSON.parse(fs.readFileSync(INVOICE_STATE_FILE, "utf8"))
  : {};

function saveInvoices() {
  const tmp = `${INVOICE_STATE_FILE}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(invoices, null, 2), { mode: 0o600 });
  fs.renameSync(tmp, INVOICE_STATE_FILE);
}

function findInvoice(token) {
  return typeof token === "string" && TOKEN_PATTERN.test(token) && Object.hasOwn(invoices, token)
    ? invoices[token]
    : null;
}

const sha256 = (value) => crypto.createHash("sha256").update(value).digest();

// Fails closed: without a long ADMIN_API_KEY every protected route is refused.
function requireAdmin(req, res, next) {
  const expected = (process.env.ADMIN_API_KEY || "").trim();
  if (expected.length < 32) {
    return res.status(503).json({ error: "ADMIN_API_KEY (32+ characters) is not set on the server." });
  }
  const given = (req.get("authorization") || "").replace(/^Bearer /, "");
  if (!crypto.timingSafeEqual(sha256(given), sha256(expected))) {
    return res.status(401).json({ error: "Invalid backend API key." });
  }
  return next();
}

// In-memory limit per IP. Behind a proxy, set TRUST_PROXY=1.
if (process.env.TRUST_PROXY) app.set("trust proxy", Number(process.env.TRUST_PROXY));
const hits = new Map();
setInterval(() => hits.clear(), 60_000).unref();
function rateLimit(req, res, next) {
  const count = (hits.get(req.ip) || 0) + 1;
  hits.set(req.ip, count);
  if (count > 60) return res.status(429).json({ error: "Too many requests. Try again in a minute." });
  return next();
}

// Mount webhook endpoint before express.json() so signature verification gets raw bytes.
app.post("/api/webhook", express.raw({ type: "application/json" }), (req, res) => {
  const stripe = getStripeClient();
  const endpointSecret = process.env.STRIPE_WEBHOOK_SECRET;

  if (!stripe || !endpointSecret || endpointSecret === "whsec_...") {
    return res.status(500).json({
      error: "Stripe webhook secret or API key is not configured on the server.",
    });
  }

  const signature = req.headers["stripe-signature"];
  if (!signature || typeof signature !== "string") {
    return res.status(400).send("Missing Stripe-Signature header.");
  }

  let event;
  try {
    event = stripe.webhooks.constructEvent(req.body, signature, endpointSecret);
  } catch (err) {
    console.error("Webhook signature verification failed.");
    return res.status(400).send("Webhook signature verification failed.");
  }

  switch (event.type) {
    case "checkout.session.completed":
    case "checkout.session.async_payment_succeeded": {
      const session = event.data.object;
      const record = findInvoice(session.metadata?.invoice_token);
      if (
        record &&
        session.payment_status === "paid" &&
        session.amount_total === record.amountMinor &&
        session.currency === record.currency
      ) {
        record.paid = true;
        record.sessionId = session.id;
        saveInvoices();
      }
      break;
    }
    case "account.updated": {
      const account = event.data.object;
      console.log(
        "Connected account updated:",
        account.id,
        "payouts_enabled:",
        Boolean(account.payouts_enabled)
      );
      break;
    }
    case "payout.paid":
    case "payout.failed": {
      const payout = event.data.object;
      console.log("Payout event:", event.type, payout.id, "status:", payout.status);
      break;
    }
    default:
      break;
  }

  return res.sendStatus(200);
});

app.use(express.json());
app.use(express.urlencoded({ extended: true }));
app.use(express.static(path.join(__dirname, "public")));
app.use("/api", rateLimit);
app.use("/api/payout", requireAdmin);

app.get("/api/config", (_req, res) => {
  const publishableKey = (process.env.STRIPE_PUBLISHABLE_KEY || "").trim();
  if (!publishableKey || publishableKey === "pk_test_...") {
    return res.status(500).json({
      error: "STRIPE_PUBLISHABLE_KEY is not configured. See STRIPE_INTEGRATION_TODO.md.",
    });
  }
  return res.json({ publishableKey });
});

// Business only: register what a customer owes. Returns the paid state if already registered.
app.post("/api/invoices", requireAdmin, async (req, res) => {
  const invoiceId = sanitizeMetadataValue(req.body?.invoiceId, 64);
  const invoiceNumber = sanitizeMetadataValue(req.body?.invoiceNumber, 64);
  const amountMinor = req.body?.amountMinor;
  const currency = String(req.body?.currency || "").toLowerCase();
  const interval = req.body?.interval || null;
  if (
    !invoiceId ||
    !invoiceNumber ||
    !Number.isInteger(amountMinor) ||
    amountMinor < 50 ||
    amountMinor > 99999999 ||
    !ALLOWED_CURRENCIES.has(currency) ||
    (interval !== null && !Object.hasOwn(INTERVALS, interval))
  ) {
    return res.status(400).json({ error: "Invalid invoice number, amount, currency or interval." });
  }

  const same = Object.entries(invoices).filter(
    ([, r]) => r.invoiceId === invoiceId && r.invoiceNumber === invoiceNumber
  );
  const match = same.find(
    ([, r]) => !r.void && r.amountMinor === amountMinor && r.currency === currency && r.interval === interval
  );
  if (match) {
    return res.json({ token: match[0], paid: match[1].paid, sessionId: match[1].sessionId || null });
  }

  // The amount changed: close older unpaid links so they cannot be paid anymore.
  try {
    for (const [, old] of same.filter(([, r]) => !r.paid && !r.void)) {
      if (old.sessionId) {
        const stripe = getStripeClient();
        if (!stripe) {
          return res.status(500).json({ error: "STRIPE_SECRET_KEY is not configured on the server." });
        }
        const session = await stripe.checkout.sessions.retrieve(old.sessionId);
        if (session.status === "complete") {
          return res.status(409).json({ error: "An earlier payment for this invoice is still processing." });
        }
        if (session.status === "open") await stripe.checkout.sessions.expire(old.sessionId);
      }
      old.void = true;
    }
  } catch (err) {
    console.error("Failed to close an older Checkout Session:", err.type || err.message);
    return res.status(500).json({ error: "Unable to replace the earlier payment link." });
  }

  const token = crypto.randomBytes(24).toString("hex");
  invoices[token] = { invoiceId, invoiceNumber, amountMinor, currency, interval, paid: false, attempt: 0 };
  saveInvoices();
  return res.status(201).json({ token, paid: false, sessionId: null });
});

// Public: the unguessable token only reveals what the payer needs to see.
app.get("/api/invoices/:token", (req, res) => {
  const record = findInvoice(req.params.token);
  if (!record || record.void) return res.status(404).json({ error: "Invoice link is not valid." });
  const { invoiceNumber, amountMinor, currency, interval, paid } = record;
  return res.json({ invoiceNumber, amountMinor, currency, interval, paid });
});

// Public: the request carries only a token. The price comes from the stored invoice.
async function handleCreateCheckoutSession(req, res) {
  const stripe = getStripeClient();
  if (!stripe) {
    return res.status(500).json({ error: "STRIPE_SECRET_KEY is not configured on the server." });
  }
  const token = req.body?.token;
  const record = findInvoice(token);
  if (!record || record.void) return res.status(404).json({ error: "Invoice link is not valid." });
  if (record.paid) return res.status(409).json({ error: "This invoice is already paid." });

  try {
    if (record.sessionId) {
      const existing = await stripe.checkout.sessions.retrieve(record.sessionId);
      if (existing.status === "open") return res.json({ client_secret: existing.client_secret });
      if (existing.status === "complete") {
        return res.status(409).json({ error: "A payment for this invoice was already submitted." });
      }
      record.sessionId = null;
      record.attempt += 1;
    }

    const recurring = record.interval ? INTERVALS[record.interval] : null;
    const params = {
      ui_mode: "form",
      billing_address_collection: "auto",
      phone_number_collection: { enabled: false },
      automatic_tax: { enabled: false },
      submit_type: "auto",
      saved_payment_method_options: {
        payment_method_save: "enabled",
      },
      integration_identifier: "custom_embedded_web_0001",
      mode: recurring ? "subscription" : "payment",
      return_url: `${getValidatedDomain()}/return.html?session_id={CHECKOUT_SESSION_ID}`,
      line_items: [
        {
          quantity: 1,
          price_data: {
            currency: record.currency,
            unit_amount: record.amountMinor,
            product_data: { name: `Invoice ${record.invoiceNumber}` },
            ...(recurring ? { recurring } : {}),
          },
        },
      ],
      metadata: { invoice_token: token, invoice_number: record.invoiceNumber },
    };
    if (recurring) {
      params.payment_method_collection = "always";
    }
    const session = await stripe.checkout.sessions.create(params, {
      idempotencyKey: `invoice-${token}-${record.attempt}`,
    });
    record.sessionId = session.id;
    saveInvoices();
    return res.json({ client_secret: session.client_secret });
  } catch (err) {
    console.error("Failed to create Stripe Checkout Session:", err.type || err.message);
    return res.status(500).json({ error: "Unable to create Checkout Session. Check server logs." });
  }
}

app.post("/api/create-checkout-session", handleCreateCheckoutSession);
app.post("/create-checkout-session", rateLimit, handleCreateCheckoutSession);

app.get("/api/checkout-session-status", async (req, res) => {
  const stripe = getStripeClient();
  if (!stripe) {
    return res.status(500).json({
      error: "STRIPE_SECRET_KEY is not configured on the server.",
    });
  }

  const sessionId = typeof req.query.session_id === "string" ? req.query.session_id.trim() : "";
  if (!SESSION_ID_PATTERN.test(sessionId)) {
    return res.status(400).json({ error: "Invalid Checkout Session ID." });
  }

  try {
    const session = await stripe.checkout.sessions.retrieve(sessionId);
    return res.json({
      status: session.status,
      payment_status: session.payment_status,
      customer_email: session.customer_details?.email || null,
      invoice_number: session.metadata?.invoice_number || null,
    });
  } catch (err) {
    console.error("Failed to retrieve Checkout Session:", err.type || err.message);
    return res.status(500).json({ error: "Unable to retrieve Checkout Session status." });
  }
});

app.get("/api/payout/status", async (_req, res) => {
  const stripe = getStripeClient();
  if (!stripe) {
    return res.status(500).json({
      error: "STRIPE_SECRET_KEY is not configured on the server. See STRIPE_INTEGRATION_TODO.md.",
    });
  }

  const accountId = readConnectedAccountId();
  if (!accountId) {
    return res.json({
      configured: false,
      account_id: null,
      payouts_enabled: false,
      charges_enabled: false,
      details_submitted: false,
      requirements_due: [],
      destination: null,
      payout_schedule: null,
      recent_payouts: [],
      owner_email: DEFAULT_OWNER_EMAIL,
      company_name: DEFAULT_COMPANY_NAME,
      note: DEFAULT_OWNER_EMAIL
        ? `No payout destination connected yet for ${DEFAULT_COMPANY_NAME} (${DEFAULT_OWNER_EMAIL}). Tap Setup Payout Destination to complete Stripe onboarding.`
        : `No payout destination connected yet for ${DEFAULT_COMPANY_NAME}. Tap Setup Payout Destination to complete Stripe onboarding.`,
    });
  }

  try {
    const account = await stripe.accounts.retrieve(accountId, {
      expand: ["external_accounts"],
    });

    let recentPayouts = [];
    try {
      const payoutList = await stripe.payouts.list(
        { limit: 5 },
        { stripeAccount: accountId }
      );
      recentPayouts = (payoutList.data || []).map((p) => ({
        id: p.id,
        amount: p.amount / 100,
        currency: (p.currency || "usd").toUpperCase(),
        status: p.status,
        arrival_date: p.arrival_date ? p.arrival_date * 1000 : null,
      }));
    } catch {
      recentPayouts = [];
    }

    const schedule = account.settings?.payouts?.schedule;
    return res.json({
      configured: true,
      account_id: account.id,
      payouts_enabled: Boolean(account.payouts_enabled),
      charges_enabled: Boolean(account.charges_enabled),
      details_submitted: Boolean(account.details_submitted),
      requirements_due: Array.isArray(account.requirements?.currently_due)
        ? account.requirements.currently_due.slice(0, 10)
        : [],
      destination: summarizeExternalAccount(account),
      payout_schedule: schedule
        ? {
            interval: schedule.interval || "daily",
            delay_days: typeof schedule.delay_days === "number" ? schedule.delay_days : null,
          }
        : null,
      recent_payouts: recentPayouts,
      owner_email: account.email || DEFAULT_OWNER_EMAIL,
      company_name: account.business_profile?.name || account.company?.name || DEFAULT_COMPANY_NAME,
      note: null,
    });
  } catch (err) {
    console.error("Failed to retrieve payout destination status:", err.type || err.message);
    return res.status(500).json({
      error: "Unable to load payout destination status from Stripe.",
    });
  }
});

app.post("/api/payout/onboarding-link", async (req, res) => {
  const stripe = getStripeClient();
  if (!stripe) {
    return res.status(500).json({
      error: "STRIPE_SECRET_KEY is not configured on the server. See STRIPE_INTEGRATION_TODO.md.",
    });
  }

  const domain = getValidatedDomain();
  if (domain === PLACEHOLDER_RETURN_ORIGIN) {
    return res.status(400).json({
      error: "Set DOMAIN in server/.env to your server origin before starting payout onboarding.",
    });
  }

  const requestedCountry =
    typeof req.body?.country === "string" ? req.body.country.trim().toUpperCase() : "US";
  const country =
    COUNTRY_CODE_PATTERN.test(requestedCountry) && ALLOWED_PAYOUT_COUNTRIES.has(requestedCountry)
      ? requestedCountry
      : "US";

  const requestedEmail =
    typeof req.body?.email === "string" ? req.body.email.trim().slice(0, 254) : "";
  const validEmail = EMAIL_PATTERN.test(requestedEmail)
    ? requestedEmail
    : EMAIL_PATTERN.test(DEFAULT_OWNER_EMAIL)
      ? DEFAULT_OWNER_EMAIL
      : undefined;

  const companyName = DEFAULT_COMPANY_NAME || "OISTARS";

  try {
    let accountId = readConnectedAccountId();
    if (!accountId) {
      const accountParams = {
        type: "express",
        country,
        capabilities: {
          card_payments: { requested: true },
          transfers: { requested: true },
        },
        business_type: "company",
        company: {
          name: companyName,
        },
        business_profile: {
          name: companyName,
        },
        metadata: {
          company: companyName,
        },
      };
      if (validEmail) {
        accountParams.email = validEmail;
        accountParams.metadata.owner_email = validEmail;
      }
      const account = await stripe.accounts.create(accountParams);
      accountId = account.id;
      saveConnectedAccountId(accountId);
    }

    const accountLink = await stripe.accountLinks.create({
      account: accountId,
      refresh_url: `${domain}/payout-return.html?refresh=1`,
      return_url: `${domain}/payout-return.html`,
      type: "account_onboarding",
    });

    return res.json({
      url: accountLink.url,
      account_id: accountId,
      expires_at: accountLink.expires_at,
    });
  } catch (err) {
    console.error("Failed to create Stripe payout onboarding link:", err.type || err.message);
    return res.status(500).json({
      error: "Unable to start Stripe payout onboarding. Verify Connect is enabled in your Stripe Dashboard.",
    });
  }
});

app.post("/api/payout/dashboard-link", async (_req, res) => {
  const stripe = getStripeClient();
  if (!stripe) {
    return res.status(500).json({
      error: "STRIPE_SECRET_KEY is not configured on the server.",
    });
  }

  const accountId = readConnectedAccountId();
  if (!accountId) {
    return res.status(404).json({
      error: "No payout destination account exists yet. Complete payout setup first.",
    });
  }

  try {
    const loginLink = await stripe.accounts.createLoginLink(accountId);
    return res.json({ url: loginLink.url });
  } catch (err) {
    console.error("Failed to create Stripe Express login link:", err.type || err.message);
    return res.status(500).json({
      error: "Unable to open Stripe payout dashboard. Ensure onboarding is submitted first.",
    });
  }
});

app.post("/api/payout/iban", async (req, res) => {
  const stripe = getStripeClient();
  if (!stripe) {
    return res.status(500).json({
      error: "STRIPE_SECRET_KEY is not configured on the server. See STRIPE_INTEGRATION_TODO.md.",
    });
  }

  const accountId = readConnectedAccountId();
  if (!accountId) {
    return res.status(400).json({
      error: "Start Stripe payout onboarding first so a connected account ID exists before linking an IBAN.",
    });
  }

  const iban = normalizeIban(req.body?.iban);
  if (!isValidIban(iban)) {
    return res.status(400).json({
      error: "Please enter a valid IBAN (ISO 13616 format and MOD-97 check failed).",
    });
  }

  const country = iban.slice(0, 2);
  if (!ALLOWED_PAYOUT_COUNTRIES.has(country) || !IBAN_DEFAULT_CURRENCIES[country]) {
    return res.status(400).json({
      error: `IBAN country '${country}' is not enabled for payouts on this server.`,
    });
  }

  const requestedCurrency =
    typeof req.body?.currency === "string"
      ? req.body.currency.trim().toUpperCase()
      : IBAN_DEFAULT_CURRENCIES[country];
  const currency = ALLOWED_IBAN_CURRENCIES.has(requestedCurrency)
    ? requestedCurrency
    : IBAN_DEFAULT_CURRENCIES[country];

  const accountHolderName =
    typeof req.body?.accountHolderName === "string"
      ? req.body.accountHolderName.trim().slice(0, 120)
      : DEFAULT_COMPANY_NAME;
  if (!accountHolderName) {
    return res.status(400).json({
      error: "Account holder name is required to link an IBAN payout bank account.",
    });
  }

  const rawHolderType =
    typeof req.body?.accountHolderType === "string"
      ? req.body.accountHolderType.trim().toLowerCase()
      : "company";
  const accountHolderType = ALLOWED_HOLDER_TYPES.has(rawHolderType) ? rawHolderType : "company";

  try {
    // Send IBAN straight to Stripe without logging or persisting the raw number locally.
    const externalAccount = await stripe.accounts.createExternalAccount(accountId, {
      external_account: {
        object: "bank_account",
        country,
        currency: currency.toLowerCase(),
        account_holder_name: accountHolderName,
        account_holder_type: accountHolderType,
        account_number: iban,
      },
      default_for_currency: true,
    });

    return res.json({
      destination: {
        type: "bank_account",
        label: externalAccount.bank_name || "IBAN Bank Account",
        last4: externalAccount.last4 || iban.slice(-4),
        country: (externalAccount.country || country).toUpperCase(),
        currency: (externalAccount.currency || currency).toUpperCase(),
        default_for_currency: Boolean(externalAccount.default_for_currency),
        is_iban: true,
      },
    });
  } catch (err) {
    console.error("Failed to attach IBAN external account:", err.type || "api_error");
    return res.status(400).json({
      error:
        "Stripe could not attach this IBAN via API. Express accounts may require entering your IBAN inside the Stripe-hosted onboarding page or Dashboard.",
    });
  }
});

app.listen(port, () => {
  console.log(`Oistars Stripe Checkout server running on http://localhost:${port}`);
});
