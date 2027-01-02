// Validates server/.env readiness without printing any secret values.
require("dotenv").config();

const rawOrigin = (process.env.DOMAIN || process.env.CHECKOUT_BACKEND_URL || "").trim();
let originStatus = "MISSING";
if (rawOrigin) {
  try {
    const parsed = new URL(rawOrigin);
    if (parsed.protocol === "https:") {
      originStatus = `OK (HTTPS: ${parsed.origin})`;
    } else if (parsed.protocol === "http:" && ["localhost", "127.0.0.1", "10.0.2.2"].includes(parsed.hostname)) {
      originStatus = `OK (local dev HTTP: ${parsed.origin})`;
    } else {
      originStatus = "WARN (use HTTPS for non-local hosts)";
    }
  } catch {
    originStatus = "INVALID URL";
  }
}

const pk = (process.env.STRIPE_PUBLISHABLE_KEY || "").trim();
const sk = (process.env.STRIPE_SECRET_KEY || "").trim();
const wh = (process.env.STRIPE_WEBHOOK_SECRET || "").trim();
const adminKey = (process.env.ADMIN_API_KEY || "").trim();
const pontoReady = Boolean(process.env.PONTO_CLIENT_ID && process.env.PONTO_CLIENT_SECRET);

const checks = [
  ["DOMAIN / CHECKOUT_BACKEND_URL", originStatus, originStatus.startsWith("OK")],
  ["STRIPE_PUBLISHABLE_KEY", pk && pk !== "pk_test_..." ? "OK (set)" : "MISSING/placeholder", Boolean(pk && pk !== "pk_test_...")],
  ["STRIPE_SECRET_KEY", sk && sk !== "sk_test_..." ? "OK (set)" : "MISSING/placeholder", Boolean(sk && sk !== "sk_test_...")],
  ["STRIPE_WEBHOOK_SECRET", wh && wh !== "whsec_..." ? "OK (set)" : "MISSING/placeholder", Boolean(wh && wh !== "whsec_...")],
  ["ADMIN_API_KEY (32+ chars)", adminKey.length >= 32 ? `OK (${adminKey.length} chars)` : `MISSING/short (${adminKey.length}/32)`, adminKey.length >= 32],
  ["PONTO_CLIENT_ID / SECRET", pontoReady ? "OK (set)" : "OPTIONAL (unset)", true],
];

for (const [name, status] of checks) {
  console.log(`${name.padEnd(32)} ${status}`);
}

const failed = checks.some(([, , ok]) => !ok);
if (failed) {
  console.error("\nOne or more required env variables are missing or invalid in server/.env.");
  process.exit(1);
}
console.log("\nAll required checkout backend environment variables are ready.");
