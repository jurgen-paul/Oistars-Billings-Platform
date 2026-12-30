# Stripe Integration TODO

This file is the single source of truth for completing your **Stripe Embedded Checkout Form** integration across the Node.js server (`server/`) and the Android app (`app/`).

---

## Values to Replace

The following values are placeholders and must be updated before going live.

**Files containing placeholders:**
- [server/server.js](server/server.js)
- [server/.env.example](server/.env.example)
- [.env.example](.env.example)

| Field | Current Value | What to Set |
|-------|--------------|-------------|
| `mode` | `subscription` (default when not passed) | Set to `"payment"` for one-time charges or `"subscription"` for recurring billing. (`payment_method_collection: "always"` is automatically included only when `mode === "subscription"`.) |
| `return_url` | `${domain}/return.html?session_id={CHECKOUT_SESSION_ID}` (falls back to `https://example.com/return.html?session_id={CHECKOUT_SESSION_ID}`) | Set `DOMAIN` in `server/.env` to your actual HTTPS origin. Keep the `{CHECKOUT_SESSION_ID}` template. |
| `line_items[].price` | `price_...` | Your actual Stripe Price ID from the [Stripe Dashboard](https://dashboard.stripe.com/prices) or API. |
| `STRIPE_SECRET_KEY` (`server/.env`) | `sk_test_...` | Your Stripe secret key from the [API Keys page](https://dashboard.stripe.com/test/apikeys). **Never** put this key in the root Android `.env`. |
| `STRIPE_PUBLISHABLE_KEY` (`server/.env` & root `.env`) | `pk_test_...` | Your Stripe publishable key from the [API Keys page](https://dashboard.stripe.com/test/apikeys). |
| `STRIPE_WEBHOOK_SECRET` (`server/.env`) | `whsec_...` | Your webhook signing secret from [Workbench → Webhooks](https://dashboard.stripe.com/workbench/webhooks). |
| `DOMAIN` (`server/.env`) | `http://localhost:8000` | The public HTTPS origin hosting `server/server.js` (e.g. `https://YOUR-BACKEND-DOMAIN`). |
| `CHECKOUT_BACKEND_URL` (root `.env` / Secrets panel) | `http://localhost:8000/create-checkout-session` | Set to `https://YOUR-BACKEND-DOMAIN/create-checkout-session` (or your HTTPS origin) once deployed. |

---

## Configured Parameters

These parameters were configured in Checkout Studio and are already set correctly using Stripe API version `2026-12-16.endive` (no legacy preview header required).

**Files containing these parameters:**
- [server/server.js](server/server.js)

| Parameter | Value |
|-----------|-------|
| `ui_mode` | `"form"` |
| `billing_address_collection` | `"auto"` |
| `phone_number_collection` | `{ enabled: false }` |
| `automatic_tax` | `{ enabled: false }` |
| `payment_method_collection` | `"always"` (included only when `mode === "subscription"`) |
| `submit_type` | `"auto"` |
| `saved_payment_method_options` | `{ payment_method_save: "enabled" }` |
| `integration_identifier` | `"custom_embedded_web_0001"` |

---

## Setup and Next Steps

### 1. Server Environment Variables & Dependencies
1. Navigate to `server/` and install packages:
   ```bash
   cd server
   npm install
   ```
2. Copy `server/.env.example` to `server/.env` and fill in `STRIPE_SECRET_KEY`, `STRIPE_PUBLISHABLE_KEY`, `STRIPE_WEBHOOK_SECRET`, and `DOMAIN`.
3. Start the server:
   ```bash
   npm start
   ```
4. For production, deploy `server/` behind HTTPS and point `DOMAIN` and the Android app's `CHECKOUT_BACKEND_URL` to that HTTPS origin.

### 2. Android App Secrets
- Set `STRIPE_PUBLISHABLE_KEY` and `CHECKOUT_BACKEND_URL` in the **Secrets panel in AI Studio** (mirrors root [.env.example](.env.example)).
- `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`, and `DOMAIN` are explicitly excluded from Android `BuildConfig` via `secrets.ignoreList` in [app/build.gradle.kts](app/build.gradle.kts) so private keys are never packaged inside the APK.

### 3. Project Structure of New Files Created
- [server/package.json](server/package.json) — Minimal Node.js manifest (`express`, `stripe`, `dotenv`)
- [server/.env.example](server/.env.example) — Server-only Stripe environment variables template
- [server/server.js](server/server.js) — Express server exposing:
  - `POST /api/create-checkout-session` & `POST /create-checkout-session` → returns `{ client_secret }`
  - `GET /api/config` → returns `{ publishableKey }`
  - `GET /api/checkout-session-status` → retrieves verified Checkout Session status
  - `POST /api/webhook` → verifies `Stripe-Signature` using raw request bytes and handles `checkout.session.completed`
- [server/public/checkout.html](server/public/checkout.html) — Loads `https://js.stripe.com/dahlia/stripe.js` directly from Stripe's CDN and provides `<div id="checkout-form">`
- [server/public/checkout.js](server/public/checkout.js) — Initializes `stripe.initCheckoutFormSdk({ clientSecret, appearance })`, mounts the embedded form (`layout: "expanded"`), and wires `confirm`
- [server/public/return.html](server/public/return.html) — Return page that verifies `session_id` status via `/api/checkout-session-status`
- [app/src/main/java/com/example/util/StripeCheckoutClient.kt](app/src/main/java/com/example/util/StripeCheckoutClient.kt) — Android helper to launch the embedded checkout page or call `POST /api/create-checkout-session`

### 4. How the Integration Works (Flow Overview)
1. In the Android app, opening an unpaid invoice shows **Pay with Stripe** inside `InvoiceDetailDialog`.
2. Tapping **Pay with Stripe** opens `${CHECKOUT_BACKEND_URL}/checkout.html?mode=<payment|subscription>&invoice_id=<id>&invoice_number=<num>` in the device browser (`payment` for one-time invoices, `subscription` for recurring invoices).
3. `checkout.js` fetches the publishable key from `GET /api/config` and sends `POST /api/create-checkout-session` to receive `{ client_secret }`.
4. `stripe.initCheckoutFormSdk({ clientSecret, appearance })` mounts the Stripe-hosted embedded payment form iframe inside `#checkout-form`.
5. When the customer submits payment, `checkoutForm.on("confirm")` invokes `loadActionsResult.actions.confirm({ formConfirmEvent: event })`.
6. Stripe redirects the customer to `/return.html?session_id={CHECKOUT_SESSION_ID}`, which queries `/api/checkout-session-status`.
7. Stripe sends a signed `checkout.session.completed` webhook event to `POST /api/webhook` for authoritative fulfillment.

### 5. Testing Credit Card Numbers & Test Modes
Use Stripe test keys (`pk_test_...` / `sk_test_...`) with these official test cards:
- **Visa (succeeds):** `4242 4242 4242 4242` (any future expiry, any 3-digit CVC, any ZIP/postal)
- **Visa (declined):** `4000 0000 0000 0002`
- **3D Secure authentication required:** `4000 0025 0000 3155`

For local webhook testing with the Stripe CLI:
```bash
stripe listen --forward-to localhost:4242/api/webhook
```
Copy the printed `whsec_...` value into `server/.env` as `STRIPE_WEBHOOK_SECRET`.

### 6. Payout Destination Setup (Stripe Connect Express)
- **Owner account defaults:** `joeyaleskantelt1@gmail.com` • Company: **OISTARS** (configurable via `STRIPE_OWNER_EMAIL` and `STRIPE_COMPANY_NAME` in `server/.env`).
- New backend endpoints in [server/server.js](server/server.js):
  - `GET /api/payout/status` — returns `configured`, `payouts_enabled`, `details_submitted`, `owner_email`, `company_name`, non-sensitive `destination` summary (`bank_name`/brand, `last4`, `country`, `currency`, `is_iban`), payout schedule, and recent payouts.
  - `POST /api/payout/onboarding-link` — creates an Express account for **OISTARS** (pre-filled with `joeyaleskantelt1@gmail.com`) and returns a single-use Stripe-hosted `account_onboarding` URL.
  - `POST /api/payout/iban` — validates the submitted IBAN (ISO 13616 + MOD-97 checksum), forwards it directly to `stripe.accounts.createExternalAccount(...)` without logging or storing the full IBAN locally, and returns only masked metadata (`last4`, `country`, `currency`). *(Note: Stripe Express accounts may require entering your IBAN inside the Stripe-hosted onboarding page or Dashboard; direct API attachment works out of the box on Custom accounts or accounts with external-account API permissions.)*
  - `POST /api/payout/dashboard-link` — returns a Stripe Express login link for managing an already-onboarded bank account or debit card.
- Official Stripe test IBAN (test mode only): `DE89 3704 0044 0532 0130 00` (`EUR`, Germany).
- New hosted return/refresh page: [server/public/payout-return.html](server/public/payout-return.html).
- New Android helper & dialog: [StripePayoutClient.kt](app/src/main/java/com/example/util/StripePayoutClient.kt) and [PayoutDestinationDialog.kt](app/src/main/java/com/example/ui/components/PayoutDestinationDialog.kt) (opened from the **Payout Destination** card on the Dashboard).
- To enable in Stripe:
  1. Sign in to the Stripe Dashboard with `joeyaleskantelt1@gmail.com` (company **OISTARS**) and turn on **Stripe Connect** (Express accounts).
  2. Set `STRIPE_SECRET_KEY`, `STRIPE_PUBLISHABLE_KEY`, `STRIPE_WEBHOOK_SECRET`, and `DOMAIN` in `server/.env` (HTTPS in production).
  3. (Optional) Set `STRIPE_CONNECTED_ACCOUNT_ID=acct_...` in `server/.env` if linking an existing Express account.
  4. Replace the local `server/.payout-account.json` file persistence with your production database before deploying to multiple instances.
  5. Subscribe your webhook endpoint to `account.updated`, `payout.paid`, and `payout.failed`.
- For **single-business direct payouts** (no Connect accounts), you can configure the IBAN payout bank account directly in the Stripe Dashboard under **Settings → Bank accounts and scheduling**.

### 7. Optional Python FastAPI Hosted Checkout Backend
- [backend/main.py](backend/main.py) — FastAPI endpoint `POST /create-checkout-session` using `StripeClient` with `integration_identifier: "web_checkout_qzvtkmra"` returning `{"url": session.url}` (hosted Stripe Checkout).
- [backend/requirements.txt](backend/requirements.txt) & [backend/.env.example](backend/.env.example) — server-only variables (`STRIPE_SECRET_KEY`, `STRIPE_PRICE_ID`, `APP_URL`).
- Run locally:
  ```bash
  cd backend
  pip install -r requirements.txt
  uvicorn main:app --host 0.0.0.0 --port 8000
  ```
- The Android client automatically handles both `{"url": "..."}` (FastAPI hosted Checkout, strictly validated to `https://*.stripe.com`) and `{"client_secret": "..."}` (Node.js embedded form in `server/server.js`).

### 8. Next Steps
- Replace `price_...` with real Price IDs (or dynamically map invoice amounts/items to Stripe Prices or inline `price_data` for one-time invoices).
- Connect `checkout.session.completed` in `server/server.js` to your persistent database to mark invoices as `Paid`, record the transaction ID, and trigger fulfillment/receipt emails.
- Restrict access/origin and add authentication to `POST /create-checkout-session`, `POST /api/create-checkout-session`, `POST /api/payout/onboarding-link`, `POST /api/payout/iban`, and `POST /api/payout/dashboard-link` before exposing the server publicly.
- If you want in-app deep linking back from `return.html` or `payout-return.html` to Oistars Billing, add an Android App Link / intent filter matching your hosted return URL.

### Resources
- Stripe Support: https://support.stripe.com
- Stripe MCP Documentation: https://docs.stripe.com/mcp
- Stripe API Keys Best Practices: https://docs.stripe.com/keys-best-practices
