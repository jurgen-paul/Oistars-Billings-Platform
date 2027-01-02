# Oistars Billing & Automated Invoicing App

[![Security Policy](https://img.shields.io/badge/Security-Policy-2E7D32?logo=shield)](SECURITY.md)
[![ProGuard / R8](https://img.shields.io/badge/ProGuard%2FR8-Configured-386B1F?logo=android)](docs/PROGUARD_R8.md)
[![OpenSSF Scorecard Guide](https://img.shields.io/badge/OpenSSF-Scorecard%20Ready-1565C0?logo=openssf)](docs/SSF_BADGES.md)
[![Stripe Payments](https://img.shields.io/badge/Payments-Stripe%20Hosted-635BFF?logo=stripe)](STRIPE_INTEGRATION_TODO.md)
[![Privacy Policy](https://img.shields.io/badge/Privacy-Policy-424940)](PRIVACY_POLICY.md)
[![Data Agreement](https://img.shields.io/badge/Data%20User-Agreement-424940)](DATA_USER_AGREEMENT.md)

![Billing App Banner](app/src/main/res/drawable/img_billing_banner_1786298580408.jpg)

An Android application built with **Kotlin** and **Jetpack Compose**, featuring a modern **Sleek Interface** design theme (`#386B1F` organic forest green, `#D7E8CD` soft sage containers, `#FBFDF8` light background, pill chips, and smooth rounded cards).

---

## 🌟 Key Features

### 1. Validated Invoice Generation Form (`CreateInvoiceDialog.kt`)
* **Customer Selection & Direct Entry**:
  * Select existing clients from a dropdown menu.
  * Toggle **New Customer Mode** to enter customer details directly inline with real-time field validation (Name minimum length, Email format validation).
* **Payment Terms & Due Dates**:
  * Input custom payment terms in days with integer validation (1–365 days) and instant due date display.
* **Dynamic Line Items & Amount Validation**:
  * Add multiple products or services dynamically.
  * Validation for item title, positive unit price ($), positive quantity, and non-negative tax percentage (%).
  * Real-time calculation per item total.
* **Live Billing Breakdown**:
  * Dynamic calculation of Subtotal, Estimated Tax, and Grand Total Amount Payable.
* **Automated Recurring Schedules**:
  * Toggle automated recurring invoicing (Weekly, Bi-weekly, Monthly, Annual).
* **Interactive Form Validation Banner**:
  * Clear visual feedback with red error borders, supporting helper text, and error banner if inputs are invalid.
  * Form submit button disabled until all customer and billing amount criteria pass validation.

### 2. PDF Export & Email Sharing (`PdfInvoiceExporter.kt`)
* **A4 PDF Document Generation**:
  * Native PDF canvas generation featuring brand headers, invoice number badge, issue/due dates, client details, itemized service table, and total summary box.
* **Direct Email Sharing**:
  * One-tap **Send by Mail** button triggers `Intent.ACTION_SEND` with pre-filled recipient email, subject, body summary, and attached PDF via Android `FileProvider`.
* **PDF Document Export**:
  * Export PDF documents directly to cache/sharing dialog for local saving or external app distribution.

### 3. Client Management Module (`ClientsScreen.kt` & `ClientDetailDialog.kt`)
* **Client Directory & Saving**:
  * Save client profiles including contact name, company/organization name, billing email, phone number, address, and preferred currency.
  * Search clients by name, company, email, or phone.
* **Total Billed & Financial Tracking**:
  * Live calculated metrics per client showing Total Billed ($), Total Paid ($), and Outstanding Balance ($).
* **Detailed Client Profile & Payment History**:
  * Dedicated Client Detail Dialog featuring financial summary cards.
  * **Invoices Tab**: Complete history of all invoices issued to the client with live status indicators and direct navigation to invoice details / PDF generation.
  * **Payments Tab**: Itemized timeline of all incoming payment transactions (Transaction Ref, Payment Method, Amount, Date, Status).
  * **Edit Client Details**: Built-in editor to update client contact information and billing details.

### 4. Sleek Interface Theme
* **Forest Green Accent (`#386B1F`)**: Strong visual identity for call-to-action buttons, active states, and totals.
* **Soft Sage Containers (`#D7E8CD`)**: Gentle background highlights for metrics, card headers, and summary sections.
* **Spacious Layouts**: 24dp/28dp rounded surfaces, pill-shaped filter chips, and clean Material 3 typography.

---

## 📱 Tech Stack & Architecture

* **Framework**: Jetpack Compose & Material Design 3
* **Language**: Kotlin
* **Architecture**: MVVM with Kotlin Flow & StateFlow
* **Data Layer**: Room Local Database with DAO pattern
* **Image Assets**: Native Android Drawable Resources

---

## 🚀 Getting Started

1. Open project in Android Studio or AI Studio Build.
2. Build and run on target device or streaming emulator.
3. Tap **+ Create Invoice** floating action button to launch the validated invoice input form.

---

## 📚 Documentation & Compliance

| Document | Description |
| :--- | :--- |
| [User Manual](docs/USER_MANUAL.md) | Step-by-step guide for invoices, clients, auto-rules, Stripe Checkout & IBAN payouts |
| [Stripe Integration TODO](STRIPE_INTEGRATION_TODO.md) | Checkout & Connect Express setup, FastAPI/Node.js backends, test cards & test IBAN |
| [Google Pay & Wallet MCP](docs/GOOGLE_PAY_MCP.md) | Official Google Pay & Wallet Developer MCP server setup (`.mcp.json` & `.vscode/mcp.json`) |
| [Security Policy](SECURITY.md) | Vulnerability reporting, secret isolation, HTTPS & webhook safeguards |
| [ProGuard / R8 Guide](docs/PROGUARD_R8.md) | Release shrinking/obfuscation rules ([app/proguard-rules.pro](app/proguard-rules.pro)) |
| [OpenSSF & Badges Guide](docs/SSF_BADGES.md) | Live OpenSSF Scorecard workflow & badge activation instructions |
| [Privacy Policy](PRIVACY_POLICY.md) | Local Room storage, Stripe processing, IBAN handling & permissions |
| [Data User Agreement](DATA_USER_AGREEMENT.md) | License, data ownership, third-party processor terms & disclaimers |
