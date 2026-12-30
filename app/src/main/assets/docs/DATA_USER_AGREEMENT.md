# Data User Agreement — Oistars Billing

**Effective Date:** December 30, 2026  
**Provider:** OISTARS  
**Contact:** `joeyaleskantelt1@gmail.com` / `oistarsentertainment@gmail.com`

> *Legal Notice: This Data User Agreement is a structured operational template tailored to Oistars Billing. Have qualified legal counsel review and finalize jurisdiction-specific clauses (governing law, arbitration, liability caps, and DPA schedules) before commercial deployment.*

---

## 1. Acceptance of Agreement
By installing, accessing, or using the **Oistars Billing** Android application or companion checkout/payout services (collectively, the **"Service"**), you (**"User"** or **"Business"**) agree to be bound by this Data User Agreement and the [Privacy Policy](PRIVACY_POLICY.md).

---

## 2. License & Permitted Use
OISTARS grants you a limited, non-exclusive, non-transferable, revocable license to use the Service for lawful business invoicing, client record-keeping, recurring billing automation, and Stripe-integrated payment processing.

You agree **not** to:
- Use the Service for fraudulent, unlawful, or deceptive billing practices.
- Enter or transmit unauthorized payment credentials or another party's banking details without explicit consent.
- Reverse-engineer, bypass security checks, or attempt unauthorized access to backend endpoints or other accounts.
- Upload real secret API keys (`sk_live_...`, `whsec_...`) to client builds, public repositories, or screenshots.

---

## 3. Data Ownership & Responsibilities
- **Your Business Data:** You retain full ownership of all client directories, service catalogs, invoices, notes, and transaction logs entered into Oistars Billing.
- **Accuracy & Legal Compliance:** You are solely responsible for the accuracy of invoice amounts, tax calculations, payment terms, customer emails, regulatory invoicing notices, and compliance with applicable tax and accounting laws.
- **Third-Party Customer Consent:** You warrant that you have lawful authority and required notices/consent to store and invoice your customers' contact information and initiate Stripe Checkout requests.

---

## 4. Payment Processing & Payout Services (Third-Party Processor)
- Online checkout payments and payout destinations (including Connect Express onboarding and IBAN linking) are processed by **Stripe**.
- Your use of Stripe services is subject to the applicable **Stripe Services Agreement** and **Stripe Connected Account Agreement**.
- Oistars Billing acts strictly as a software interface to transmit validated checkout/payout requests and does **not** custody funds, hold bank balances, or store raw payment card numbers or full IBAN numbers.

---

## 5. Confidentiality & Security
- Both parties agree to handle non-public business and customer information using reasonable administrative and technical safeguards, as summarized in [SECURITY.md](SECURITY.md).
- If you become aware of any unauthorized access or security incident involving the Service, notify `joeyaleskantelt1@gmail.com` promptly.

---

## 6. Backups & Local Data Loss
Because Oistars Billing stores core invoice and client records locally in an on-device Room database unless connected to your own external database, **you are responsible for maintaining regular backups** (e.g., exported PDF invoices and your own server/database persistence for live Stripe events).

---

## 7. Disclaimer of Warranties & Limitation of Liability
THE SERVICE IS PROVIDED **"AS IS"** AND **"AS AVAILABLE"**, WITHOUT WARRANTIES OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE, TAX COMPLIANCE, OR UNINTERRUPTED AVAILABILITY.

TO THE MAXIMUM EXTENT PERMITTED BY LAW, OISTARS SHALL NOT BE LIABLE FOR INDIRECT, INCIDENTAL, SPECIAL, CONSEQUENTIAL, OR PUNITIVE DAMAGES, LOST PROFITS, DATA LOSS, OR THIRD-PARTY PAYMENT PROCESSOR DELAYS, DISPUTES, OR CHARGEBACKS.

---

## 8. Termination & Data Deletion
You may stop using the Service at any time by uninstalling the app (which removes local on-device records) and disconnecting your backend/Stripe keys. Provisions relating to ownership, confidentiality, disclaimers, and limitation of liability survive termination.

---

## 9. Governing Law
This Agreement is governed by the laws of **`[INSERT JURISDICTION]`**, without regard to conflict-of-law principles.

---

## 10. Contact Information
For questions regarding this Data User Agreement or data requests:
- **OISTARS:** `joeyaleskantelt1@gmail.com`
- **Operations:** `oistarsentertainment@gmail.com`
