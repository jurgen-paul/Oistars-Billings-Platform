# Oistars Billing — User Manual

Welcome to **Oistars Billing**, your small-business invoicing, recurring billing, and Stripe payout management app.

---

## Table of Contents
1. [Navigation Overview](#1-navigation-overview)
2. [Dashboard](#2-dashboard)
3. [Creating & Managing Invoices](#3-creating--managing-invoices)
4. [Paying Invoices with Stripe](#4-paying-invoices-with-stripe)
5. [Payments Feed](#5-payments-feed)
6. [Clients & Services Catalog](#6-clients--services-catalog)
7. [Automated Billing Rules](#7-automated-billing-rules)
8. [Setting Up Your Payout Destination (Stripe & IBAN)](#8-setting-up-your-payout-destination-stripe--iban)
9. [Troubleshooting & FAQ](#9-troubleshooting--faq)

---

## 1. Navigation Overview

The bottom navigation bar provides five main sections:
- **Dashboard** — Revenue summary, quick actions, payout status, and live payment feed.
- **Invoices** — Search, filter, inspect, export, email, and collect payments on invoices.
- **Payments** — Chronological log of completed payment transactions.
- **Clients** — Client directory (with billed/paid/outstanding totals) and Products & Services catalog.
- **Auto-Rules** — Recurring billing rules and one-tap automated invoice generation.

Tap the **lightning bolt icon** in the top-right bar anytime to run the automated billing engine.

---

## 2. Dashboard
- **Metric Cards (2×2 Grid):** Displays Total Revenue, Outstanding Amount, Overdue Amount, and Monthly MRR.
- **Quick Actions:**
  - **Invoice** — Opens the validated Create Invoice dialog.
  - **Auto-Run** — Runs all active automated billing rules immediately.
  - **Webhook** — Simulates a sample Stripe webhook payment for testing.
- **Payout Destination Card:** Shows whether payouts are `ACTIVE`, `PENDING`, `INCOMPLETE`, or `SETUP NEEDED`, with masked account info once linked. Tap **Setup** or **Manage** to open the Payout Destination dialog.
- **Real-Time Payment Feed:** Shows the latest captured payments.
- **Recent Invoices:** Tap any invoice card to open its full detail view.

---

## 3. Creating & Managing Invoices

### Create a New Invoice
1. Tap **Invoice** on the Dashboard or **Create Invoice** on the Invoices tab.
2. Choose an existing client from the dropdown — or switch to **New Customer Mode** to enter a new customer inline.
3. Enter payment terms in days (`1–365`).
4. Add one or more products/services with positive unit price, quantity, and tax percentage.
5. Optionally enable **Recurring Schedule** (`Weekly`, `Bi-weekly`, `Monthly`, or `Annual`).
6. Review the live Subtotal, Estimated Tax, and Grand Total breakdown, then submit.

### View, Export PDF & Email
1. Tap any invoice to open **Invoice Detail**.
2. Tap **Export PDF** to generate an A4 invoice PDF and share/save it.
3. Tap **Send by Mail** to open your email app pre-filled with the client's address, subject, summary, and attached PDF.

### Record a Manual Payment
1. Open an unpaid invoice and tap **Record / Settle Payment**.
2. Enter the payment amount (full or partial) and choose a method (`Credit Card`, `Bank Transfer`, `Stripe Direct`, or `Cash`).
3. Tap **Submit Payment** to update the invoice balance and status automatically.

---

## 4. Paying Invoices with Stripe
1. Open an unpaid invoice and tap **Pay with Stripe**.
2. Oistars Billing connects to your configured backend (`CHECKOUT_BACKEND_URL`):
   - **Hosted Checkout (FastAPI `backend/main.py`):** Opens the secure Stripe Checkout page (`checkout.stripe.com`) in your browser.
   - **Embedded Checkout (Node.js `server/server.js`):** Opens your server-hosted Stripe.js Dahlia embedded form page.
3. Recurring invoices automatically use `subscription` mode; one-time invoices use `payment` mode.

> *Note:* See [STRIPE_INTEGRATION_TODO.md](../STRIPE_INTEGRATION_TODO.md) to configure backend keys and Stripe Price IDs.

---

## 5. Payments Feed
- View all recorded transactions including transaction reference, linked invoice number, client name, method, timestamp, and amount.
- Tap the webhook simulation button when testing payment flows without a live Stripe charge.

---

## 6. Clients & Services Catalog

### Clients Tab
- Tap **Add Client** to save contact name, company, billing email, phone, and address.
- Use the search bar to filter clients by name, company, email, or phone.
- Tap any client card to open **Client Detail**, displaying:
  - Financial summary (`Total Billed`, `Total Paid`, `Outstanding`)
  - **Invoices** tab (history with direct navigation to PDF/payment details)
  - **Payments** tab (transaction history)
  - **Edit Details** tab (update profile or preferred currency, or delete client)

### Services Tab
- Tap **Add Item** to register reusable products or services with default unit price, unit type, and tax rate.

---

## 7. Automated Billing Rules
1. Go to **Auto-Rules** and tap to add a new recurring rule.
2. Select a client, service title, amount, billing frequency, and whether **Auto-Charge** is enabled.
3. Pause or resume rules anytime using the toggle switch, or remove outdated rules.
4. Tap **Run Auto Engine** (or the top-bar lightning bolt) to generate invoices for active rules immediately.

---

## 8. Setting Up Your Payout Destination (Stripe & IBAN)
1. Open the **Dashboard** and tap **Setup** (or **Manage**) on the **Payout Destination** card.
2. Default business metadata is pre-filled for **OISTARS** (`joeyaleskantelt1@gmail.com`).
3. Choose your payout setup method:
   - **IBAN Bank:**
     - Enter **Account Holder Name** (defaults to `OISTARS`) and your **IBAN** (spaces allowed).
     - Live ISO 13616 / MOD-97 validation verifies your IBAN and auto-selects the matching currency (`EUR`, `GBP`, `CHF`, `SEK`, `NOK`, `DKK`, `PLN`).
     - Select **Company** or **Individual** and tap **Link IBAN Destination**.
     - Your full IBAN is sent directly to Stripe via your backend and cleared immediately after linking — only the masked last 4 digits are displayed.
   - **Stripe Hosted:**
     - Choose your business country and contact email.
     - Tap **Setup Payout Destination** (or **Resume Payout Setup**) to complete KYC verification and bank linking directly on Stripe's hosted page.
4. Once submitted, tap **Refresh** to check `payouts_enabled` status and recent payouts, or **Manage in Stripe** to open your Stripe Express dashboard.

> **Test Mode IBAN (Stripe Test Keys Only):** `DE89 3704 0044 0532 0130 00`

---

## 9. Troubleshooting & FAQ

- **"CHECKOUT_BACKEND_URL is not configured":** Set `CHECKOUT_BACKEND_URL` in the **Secrets panel in AI Studio** (avoid placeholder hosts like `YOUR-BACKEND-DOMAIN`).
- **"Stripe could not attach this IBAN via API":** Stripe Express accounts often require adding your IBAN inside the Stripe-hosted onboarding page (**Stripe Hosted** tab) or directly in your Stripe Dashboard under **Settings → Bank accounts and scheduling**.
- **PDF Email App Doesn't Open:** Ensure an email client is installed and configured on the Android device.
- **No Recent Payments Shown:** Record a manual payment on any invoice, run an auto-charge rule, or tap **Webhook** on the Dashboard to generate sample payment activity.
