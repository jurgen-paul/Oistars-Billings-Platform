# Security Policy

Oistars (**Oistars Billing**) takes security and payment safety seriously. This document outlines supported versions, how to report a vulnerability, and the built-in security controls across the Android app and companion backends.

---

## Supported Versions

| Version | Supported |
| :--- | :--- |
| `1.x` (current `main`) | Yes |
| `< 1.0` | No |

---

## Reporting a Vulnerability

If you discover a security vulnerability, **do not** open a public GitHub issue or publish exploit details before it has been resolved.

Instead, report it privately to:
- **Primary Security Contact:** `joeyaleskantelt1@gmail.com`
- **Operations Contact:** `oistarsentertainment@gmail.com`

Please include:
1. A clear description of the issue and affected component (`app/` or `server/`).
2. Steps to reproduce (or a minimal proof of concept).
3. Potential impact and any suggested remediation.

### Response Timeline
- **Acknowledgment:** Within 3 business days.
- **Initial triage & severity assessment:** Within 7 business days.
- **Fix & coordinated disclosure:** Prioritized based on severity (target within 30 days for high/critical issues).

---

## Built-In Security Controls

### 1. Secrets & Key Isolation
- Private Stripe credentials (`STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`, `ADMIN_API_KEY`) live **exclusively** in server-side `.env` files (`server/.env`), which are gitignored.
- `app/build.gradle.kts` explicitly excludes `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`, `DOMAIN`, and `ADMIN_API_KEY` from Android `BuildConfig` via `secrets.ignoreList`.
- The business owner enters `ADMIN_API_KEY` at runtime in the app (`BackendAuth.kt`), stored privately and excluded from Android backups (`backup_rules.xml`, `data_extraction_rules.xml`).
- Only public/client configuration (`STRIPE_PUBLISHABLE_KEY`, `CHECKOUT_BACKEND_URL`) is declared in root `.env.example`.

### 2. Payment & Banking Data Protection
- **No stored raw card numbers:** Payments are collected on Stripe-hosted iframes (`https://js.stripe.com/dahlia/stripe.js`) or Stripe-hosted Checkout pages (`https://checkout.stripe.com`).
- **No stored full IBANs:** Submitted IBANs are validated with ISO 13616 / MOD-97 checksums, forwarded directly to Stripe (`stripe.accounts.createExternalAccount`), cleared from the Android input buffer upon submission, and never logged or saved on device or server.
- **Masked summaries only:** UI and API responses return only non-sensitive metadata (`bank_name`, `IBAN` label, country code, currency, and `last4`).

### 3. Transport & URL Validation
- `app/src/main/res/xml/network_security_config.xml` enforces HTTPS (`cleartextTrafficPermitted="false"`) for all remote hosts.
- Android validates that hosted Stripe Checkout and Connect onboarding URLs use `https://` on `stripe.com` / `*.stripe.com` before opening the browser.
- Backend endpoints validate `DOMAIN` / `APP_URL` protocols (`http:` / `https:`), `mode` values, country codes, email formats, and Checkout Session IDs (`cs_test_...` / `cs_live_...`).

### 4. Webhooks & Data Integrity
- `POST /api/webhook` in `server/server.js` mounts `express.raw({ type: "application/json" })` prior to JSON parsing and strictly verifies `Stripe-Signature` via `stripe.webhooks.constructEvent`.
- Local invoice/client storage uses Room with parameterized DAO queries.
- PDF sharing uses scoped Android `FileProvider` URIs (`content://`) — no broad storage permissions (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_*`) are requested.
- Client-side DOM updates in `server/public/*.html` and `server/public/checkout.js` use `textContent` exclusively (no `innerHTML`).

### 5. Pre-Production Hardening Checklist
- [ ] Enable `isMinifyEnabled = true` and `isShrinkResources = true` in `app/build.gradle.kts` (see [docs/PROGUARD_R8.md](docs/PROGUARD_R8.md)).
- [ ] Remove loopback (`localhost`, `127.0.0.1`, `10.0.2.2`) cleartext exceptions from release network config (move to `app/src/debug/res/xml/network_security_config.xml`).
- [x] Add authentication (`ADMIN_API_KEY`) and per-IP rate limiting in front of protected routes (`POST /api/invoices`, `/api/payout/*`, and checkout session creation).
- [ ] Replace `server/.payout-account.json` and `server/.invoices.json` with a managed database with restricted access.
- [ ] Enable OpenSSF Scorecard and Dependabot / CodeQL on GitHub (see [docs/SSF_BADGES.md](docs/SSF_BADGES.md)).
