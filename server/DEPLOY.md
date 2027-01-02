# Oistars Billing Server — Production Deploy Checklist

This backend hosts tokenized Stripe Checkout pages (with Google Pay support), webhook verification, IBAN payout setup, and optional read-only Stripe/ING balances.

## 1. Domain & DNS
- Point an **A** (and optional **AAAA**) record for your API subdomain (e.g. `api.your-domain.nl`) to your server's public IP.
- Open inbound ports **80/tcp**, **443/tcp**, and **443/udp** (HTTP/3) in your firewall.

## 2. Configure `server/.env`
Copy the template and fill in every required value (never commit `.env`):

```bash
cd server
cp .env.example .env
chmod 600 .env
```

Key variables:
- `API_DOMAIN`: Your public API hostname (no `https://`), e.g. `api.oistars.nl`
- `DOMAIN` / `CHECKOUT_BACKEND_URL`: `https://api.oistars.nl`
- `STRIPE_SECRET_KEY`: Live or test secret key (`sk_live_...` / `sk_test_...`)
- `STRIPE_PUBLISHABLE_KEY`: Matching publishable key (`pk_live_...` / `pk_test_...`)
- `STRIPE_WEBHOOK_SECRET`: Signing secret (`whsec_...`) from your Stripe webhook endpoint
- `ADMIN_API_KEY`: Generate with `openssl rand -hex 32`
- `STRIPE_OWNER_EMAIL`: `joeyaleskantelt1@gmail.com`
- `STRIPE_COMPANY_NAME`: `OISTARS`
- Optional Ponto credentials (`PONTO_CLIENT_ID`, `PONTO_CLIENT_SECRET`) for ING balance reads, account sync, and transaction feeds

Validate without printing any secrets:

```bash
npm run check-env
```

## 3. Start with Docker Compose
```bash
docker compose up -d --build
docker compose ps
```

Verify the public HTTPS health check:

```bash
curl -fsS https://$API_DOMAIN/api/health
```

Expected response: JSON with `"ok":true` and `"checkoutConfigured":true`, `"adminKeyConfigured":true`, `"webhookConfigured":true` (zero secret values are returned).

## 4. Stripe Dashboard Setup
1. **Webhook endpoint**: Add `https://<API_DOMAIN>/webhook` listening for:
   - `checkout.session.completed`
   - `checkout.session.async_payment_succeeded`
   - `invoice.payment_succeeded`
   Copy the signing secret into `STRIPE_WEBHOOK_SECRET` and run `docker compose restart billing-api`.
2. **Google Pay**: In Stripe Dashboard → **Settings → Payment methods**, enable **Google Pay**. Stripe Checkout automatically displays Google Pay on supported browsers and Android devices over HTTPS.
3. **Domain registration (if using Payment Element / Express Checkout)**: Add `<API_DOMAIN>` under **Settings → Payment methods → Payment method domains**.

## 5. Ponto Connect Setup (Optional Bank Feed)
1. Create an integration in your Ponto dashboard, link your bank account (e.g. ING), and copy the `Client ID` and `Client Secret` into `PONTO_CLIENT_ID` and `PONTO_CLIENT_SECRET` in `server/.env`.
2. Restart the server (`docker compose restart billing-api`). Credentials stay strictly server-side and OAuth tokens are cached automatically.
3. Protected endpoints (all require `Authorization: Bearer <ADMIN_API_KEY>`):
   - `GET /api/ponto/status` — checks configuration and connectivity
   - `GET /api/ponto/accounts` — lists linked accounts with masked `ibanLast4` and balances in minor units
   - `GET /api/ponto/accounts/:accountId/transactions?limit=50&after=<cursor>` — paginated bank transactions
   - `POST /api/ponto/accounts/:accountId/sync` — triggers account details/transactions sync
   - `GET /api/ponto/synchronizations/:syncId` — checks sync job status

## 6. Connect the Android App
1. Open **Oistars Billing → Setup / API Key** (or tap the key prompt from Payouts / Balances / Ponto Banking).
2. Enter your backend URL (`https://<API_DOMAIN>`) and tap **Test /api/health**.
3. Paste the exact same `ADMIN_API_KEY` from `server/.env` and save.
4. Generate a payment link from any invoice with **Payment Link & QR** to test in a browser, or open **Bank Feed** from the Live Balances card to sync and reconcile Ponto transactions.

## 7. Operations & Backups
- State files persist inside the Docker named volume `billing_data` (`/data/.invoices.json` and `/data/.payout-account.json`).
- Back up the volume regularly and monitor `docker compose logs -f billing-api caddy`.
- Rotate `ADMIN_API_KEY` periodically and update it in the Android app afterward.
