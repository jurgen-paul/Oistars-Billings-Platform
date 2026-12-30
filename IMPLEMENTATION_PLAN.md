# 🚀 Implementation Plan: CSV Export, Multi-Currency, Stripe/PayPal Integration, Dark Mode & Glass UI, Room Migration & Test Suite

This document details the complete architectural design, migration path, and implementation plan for adding CSV reporting, multi-currency conversion, Stripe and PayPal payment gateways, Dark Mode with Glassmorphism UI, Room database schema migration (v1 → v2), and unit & UI testing to the **Oistars Billing & Automated Invoicing App**.

---

## 📋 Table of Contents
- [Proposed Scope & Features](#-proposed-scope--features)
  - [1. CSV Export Engine](#1-csv-export-engine)
  - [2. Multi-Currency Support](#2-multi-currency-support)
  - [3. Stripe & PayPal Payment Gateway Integration](#3-stripe--paypal-payment-gateway-integration)
  - [4. Dark Mode & Glassmorphism UI Overhaul ("Glass UI")](#4-dark-mode--glassmorphism-ui-overhaul-glass-ui)
  - [5. Architecture & Room Database Migration (v1 → v2)](#5-architecture--room-database-migration-v1--v2)
  - [6. Complete Unit & UI Test Suite](#6-complete-unit--ui-test-suite)
- [⚠️ User & Developer Review Notes](#️-user--developer-review-notes)
- [🛠️ Detailed File Changes](#️-detailed-file-changes)
  - [Data & Domain Layer](#data--domain-layer)
  - [Payment & Export Services](#payment--export-services)
  - [UI System & Theme (Glassmorphism & Dark Mode)](#ui-system--theme-glassmorphism--dark-mode)
  - [Screens & ViewModel](#screens--viewmodel)
  - [Unit & Instrumentation Testing](#unit--instrumentation-testing)
- [🧪 Verification Plan](#-verification-plan)

---

## 🌟 Proposed Scope & Features

### 1. CSV Export Engine
- **Utility Module**: High-performance CSV string generator and file exporter for Invoices, Payments, and Client Financial Summaries.
- **Android Sharing Integration**: Native integration with `FileProvider` (`content://` URIs) enabling direct CSV sharing via Email, Slack, Drive, or local storage.

### 2. Multi-Currency Support
- **Supported Currencies**: `USD` ($), `EUR` (€), `GBP` (£), `JPY` (¥), `CAD` (C$), `AUD` (A$), `INR` (₹).
- **Exchange Engine**: Real-time conversion utilities computing base-currency metrics for aggregated financial totals (Billed, Collected, Outstanding).
- **Currency Tagging**: Granular currency attribution at Client, Invoice, and Payment levels reflected across screens, PDF invoices, and CSV exports.

### 3. Stripe & PayPal Payment Gateway Integration
- **Gateway Abstraction**: `PaymentGatewayService` interface backed by `StripeSimulator` and `PayPalSimulator`.
- **Interactive Checkout (`PaymentCheckoutDialog`)**: Modal checkout drawer for selecting payment methods (Stripe Credit Card with card validation, PayPal Express Authorization, or Cash/Bank Transfer).
- **Automatic Settlement**: Tokenization, authorization workflow, transaction reference generation (`ch_stripe_...`, `pay_paypal_...`), and instant invoice status updates.

### 4. Dark Mode & Glassmorphism UI Overhaul ("Glass UI")
- **Dynamic Theme Mode**: `ThemeMode` (Light, Dark, System Default) state management persistent across app sessions.
- **Glassmorphism Design System**: Custom reusable UI primitives:
  - `GlassCard` – Frosted glass surface with ambient translucency and dynamic gradient borders.
  - `GlassMetricCard` – Metric card highlighting financial indicators with trend badges.
  - `GlassButton` & `GlassIconButton` – Sleek translucent action components with touch ripple effects.
  - `GlassTextField` – Frosted input fields with responsive focused glow highlights.
  - `GlassHeader` – Translucent header and search controls.

### 5. Architecture & Room Database Migration (v1 → v2)
- **Database Schema Upgrade**: Bump Room database version from `1` to `2`.
- **Schema Migration (`MIGRATION_1_2`)**: Safe `ALTER TABLE` SQL execution adding `currency`, `paymentGateway`, and `gatewayReference` fields without data loss.
- **Clean Architecture Modularity**: Package separation into `domain`, `data`, `ui`, and `util`.

### 6. Complete Unit & UI Test Suite
- **ViewModel Unit Tests**: `BillingViewModelTest.kt` verifying state flows, invoice creation, exchange rate math, CSV exports, and theme toggles.
- **Room DAO Integration Tests**: `BillingDaosTest.kt` executing in-memory database queries and migration checks with Robolectric.
- **Compose UI Tests**: `BillingUiTest.kt` validating navigation, modal drawers, Glass UI components, and checkout flows.

---

## ⚠️ User & Developer Review Notes

> [!IMPORTANT]
> - **Room Database Version**: Migrates Room database schema from version `1` to version `2`. Existing data is preserved seamlessly via `MIGRATION_1_2`.
> - **Simulated Gateways**: Stripe and PayPal integrations follow realistic client-side SDK API contracts (card validation, token generation, error simulation) so UI workflows, checkout dialogs, and automated tests run seamlessly out of the box without requiring live API keys.

---

## 🛠️ Detailed File Changes

### Data & Domain Layer

| Action | File | Description |
| :--- | :--- | :--- |
| **MODIFY** | `com/example/data/model/BillingEntities.kt` | Add `currency` to `Client`, `Invoice`, `PaymentTransaction`, and `AutomatedBillingRule`. Add `paymentGateway` & `gatewayReference` to `PaymentTransaction` and `Invoice`. Define `Currency` enum. |
| **MODIFY** | `com/example/data/local/BillingDaos.kt` | Add filtering queries by currency/gateway and update insert/update operations. |
| **MODIFY** | `com/example/data/local/AppDatabase.kt` | Bump database `version = 2` and implement `MIGRATION_1_2`. |
| **MODIFY** | `com/example/data/repository/BillingRepository.kt` | Add gateway payment settlement, multi-currency conversions, and CSV data queries. |

---

### Payment & Export Services

| Action | File | Description |
| :--- | :--- | :--- |
| **NEW** | `com/example/util/CsvExporter.kt` | Generates `.csv` formatted data files for invoices, payments, and clients with `FileProvider` share intents. |
| **NEW** | `com/example/util/PaymentGatewayService.kt` | `StripeSimulator` (card validation, tokenization) and `PayPalSimulator` (account authorization, express checkout). |
| **MODIFY** | `com/example/util/PdfInvoiceExporter.kt` | Multi-currency formatting support on PDF invoice headers, line items, and totals. |

---

### UI System & Theme (Glassmorphism & Dark Mode)

| Action | File | Description |
| :--- | :--- | :--- |
| **MODIFY** | `com/example/ui/theme/Color.kt` | Define Dark Obsidian Slate (`#121811`), Midnight Emerald (`#1E3516`), Glowing Sage (`#A3D991`), and Glass color tokens. |
| **MODIFY** | `com/example/ui/theme/Theme.kt` | Add `ThemeMode` switcher (Light / Dark / System) with Glass color support. |
| **NEW** | `com/example/ui/components/GlassComponents.kt` | Primitives for `GlassCard`, `GlassMetricCard`, `GlassButton`, `GlassTextField`, and `GlassHeader`. |
| **NEW** | `com/example/ui/components/PaymentCheckoutDialog.kt` | Interactive payment modal with Stripe Credit Card, PayPal Express, and Cash/Bank transfer tabs. |

---

### Screens & ViewModel

| Action | File | Description |
| :--- | :--- | :--- |
| **MODIFY** | `com/example/ui/viewmodel/BillingViewModel.kt` | Manage `themeMode`, `baseCurrency`, CSV export workflows, and Stripe/PayPal processing methods. |
| **MODIFY** | `com/example/ui/screens/DashboardScreen.kt` | Glass UI visual styling, animated backdrop, quick CSV export trigger, and theme toggle. |
| **MODIFY** | `com/example/ui/screens/InvoicesScreen.kt` | Add CSV export button and Stripe/PayPal checkout trigger per unpaid invoice card. |
| **MODIFY** | `com/example/ui/screens/ClientsScreen.kt` | Add client currency selector and CSV summary export. |
| **MODIFY** | `com/example/MainActivity.kt` | Wire top-level `ThemeMode` state, Glass top navigation bar, and CSV share actions. |

---

### Unit & Instrumentation Testing

| Action | File | Description |
| :--- | :--- | :--- |
| **NEW** | `com/example/ui/viewmodel/BillingViewModelTest.kt` | Unit tests for ViewModel flows, CSV generation, multi-currency calculations, and theme modes. |
| **NEW** | `com/example/data/local/BillingDaosTest.kt` | Robolectric tests for Room database queries, insertion, updates, and `MIGRATION_1_2`. |
| **NEW** | `com/example/ui/GlassUiComponentsTest.kt` | Compose UI test suite for Glass components, Theme toggle, and payment checkout dialog. |

---

## 🧪 Verification Plan

### Automated Test Suite
Run local unit and Robolectric tests via Gradle:
```bash
./gradlew test
```

### Manual QA & Verification Checklist
- [ ] **Dark & Light Mode**: Toggle theme mode from top action bar across all 5 navigation screens (Dashboard, Invoices, Payments, Clients, Auto-Rules).
- [ ] **CSV Export**: Trigger CSV export from Dashboard or Invoices screen and verify `FileProvider` share dialog opens with attached `.csv` file.
- [ ] **Stripe & PayPal Checkout**: Tap "Pay Now" on an unpaid invoice, enter test card details or PayPal login, and confirm automatic status transition to `PAID`.
- [ ] **Multi-Currency Conversion**: Change client or invoice currency (`USD`, `EUR`, `GBP`, `JPY`, `INR`) and verify calculations adjust correctly across UI, PDF exports, and CSV summaries.
