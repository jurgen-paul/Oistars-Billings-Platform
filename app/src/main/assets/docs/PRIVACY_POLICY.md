# Privacy Policy — Oistars Billing

**Effective Date:** December 30, 2026  
**Operator / Company:** OISTARS  
**Contact Email:** `joeyaleskantelt1@gmail.com` / `oistarsentertainment@gmail.com`

> *Note: This Privacy Policy reflects the actual data flows implemented in the Oistars Billing application. Review with qualified legal counsel to satisfy jurisdiction-specific requirements (e.g., GDPR, UK GDPR, CCPA/CPRA) before publishing to the Google Play Store.*

---

## 1. Information We Collect & Store

### A. Data Stored Locally on Your Device
Oistars Billing uses an on-device **Room (SQLite)** database to store records you enter or manage:
- Client profiles (name, company name, email address, phone number, billing address, preferred currency)
- Products and services catalog (title, description, unit price, unit type, tax rate)
- Invoices and line items (invoice numbers, issue/due dates, statuses, amounts, notes)
- Payment transaction logs (reference ID, amount, payment method, status, timestamp)
- Automated recurring billing rules (schedule frequency, next run date, rule status)

### B. Payment & Payout Data Processed by Stripe
When you use **Pay with Stripe**, **Payout Destination Setup**, or **Link IBAN Destination**:
- **Card details** are entered exclusively inside Stripe-hosted Checkout pages or iframes (`stripe.com`) and are **never** collected, seen, or stored by Oistars Billing.
- **IBAN numbers** submitted in the Payout Destination dialog are validated locally (ISO 13616 / MOD-97), transmitted straight through your configured backend to Stripe's API, cleared from the input field on success, and **never** saved on the device or server logs.
- **Connect Express KYC & bank verification** occur solely on Stripe-hosted onboarding pages.
- Our app and backend retain only non-sensitive references such as Stripe account IDs (`acct_...`), masked last-4 digits (`•••• 3000`), bank/card labels, country codes, currencies, and payout status flags.

Stripe processes data under its own privacy policy: [https://stripe.com/privacy](https://stripe.com/privacy).

### C. Android Permissions Used
- **`INTERNET`:** Required solely to communicate with your configured Stripe Checkout / Payout backend (`CHECKOUT_BACKEND_URL`) and launch Stripe-hosted pages.
- Oistars Billing does **not** request camera, microphone, contacts, precise location, or broad media/storage permissions.

### D. Exported & Shared Files
When you tap **Export PDF** or **Send by Mail**, the generated PDF invoice is written to temporary app cache and shared only with the app you select via Android's scoped `FileProvider`.

---

## 2. How We Use Information
- To generate, organize, and track business invoices and recurring billing rules.
- To calculate billing metrics (total revenue, outstanding balances, overdue totals, MRR).
- To initiate Stripe Checkout payment sessions and Stripe Connect payout onboarding/status checks.
- To export and email invoice PDFs when you explicitly request sharing.

Oistars Billing does **not** sell personal data or use third-party advertising trackers.

---

## 3. Data Retention & Deletion
- **Local app data** remains on your device until you delete individual records (clients, automated rules) or clear app storage / uninstall the application.
- **Stripe records** (completed payments, payout accounts, tax/KYC records) are retained by Stripe in accordance with legal, accounting, and financial compliance obligations.
- To request deletion of server-side metadata or Stripe connected account records, contact `joeyaleskantelt1@gmail.com` or `oistarsentertainment@gmail.com`.

---

## 4. Security
We implement transport and storage safeguards described in [SECURITY.md](SECURITY.md), including HTTPS enforcement for remote hosts, server-side isolation of Stripe secret keys, signature-verified webhooks, and parameterized SQLite queries. No method of electronic transmission or storage is 100% infallible; if you suspect a security issue, please report it immediately per `SECURITY.md`.

---

## 5. Your Privacy Rights
Depending on your jurisdiction (including the EU/EEA, UK, and California), you may have rights to:
- Access, correct, export, or delete your personal information.
- Object to or restrict certain processing.
- Lodge a complaint with a supervisory data protection authority.

Submit privacy inquiries to `joeyaleskantelt1@gmail.com` or `oistarsentertainment@gmail.com`.

---

## 6. Children's Privacy
Oistars Billing is a business invoicing application intended for adults and businesses, not children under 13 (or 16 where applicable). We do not knowingly collect personal information from children.

---

## 7. Updates to This Policy
We may update this Privacy Policy as features evolve. Material changes will be reflected by updating the **Effective Date** at the top of this file.
