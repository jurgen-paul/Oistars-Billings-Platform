# OpenSSF & Security Standards Badges Guide

This document explains the **OpenSSF (Open Source Security Foundation)** and security badges used by **Oistars Billing**, how to wire them to your live GitHub repository, and how to enable automated checks.

---

## Badge Preview (Repository Markdown)

Replace `OWNER/REPO` with your actual GitHub organization/username and repository name after pushing to GitHub.

```markdown
<!-- Live OpenSSF Scorecard badge (activated after adding scorecard.yml workflow) -->
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/OWNER/REPO/badge)](https://scorecard.dev/viewer/?uri=github.com/OWNER/REPO)

<!-- OpenSSF Best Practices badge (activated after registering your project ID) -->
[![OpenSSF Best Practices](https://www.bestpractices.dev/projects/PROJECT_ID/badge)](https://www.bestpractices.dev/projects/PROJECT_ID)

<!-- Security & compliance documentation badges -->
[![Security Policy](https://img.shields.io/badge/Security-Policy-2E7D32?logo=shield)](SECURITY.md)
[![ProGuard / R8](https://img.shields.io/badge/ProGuard%2FR8-Configured-386B1F?logo=android)](docs/PROGUARD_R8.md)
[![Stripe Checkout](https://img.shields.io/badge/Payments-Stripe%20Hosted-635BFF?logo=stripe)](STRIPE_INTEGRATION_TODO.md)
[![Privacy Policy](https://img.shields.io/badge/Privacy-Policy-424940)](PRIVACY_POLICY.md)
```

---

## How to Activate Live OpenSSF Scorecard

1. Push this repository to GitHub (public repository, or GitHub Advanced Security for private repositories).
2. Create `.github/workflows/scorecard.yml`:

```yaml
name: OpenSSF Scorecard
on:
  branch_protection_rule:
  schedule:
    - cron: '30 1 * * 6'
  push:
    branches: [ main ]

permissions: read-all

jobs:
  analysis:
    name: Scorecard analysis
    runs-on: ubuntu-latest
    permissions:
      security-events: write
      id-token: write
    steps:
      - name: Checkout code
        uses: actions/checkout@v4
        with:
          persist-credentials: false

      - name: Run analysis
        uses: ossf/scorecard-action@v2.4.0
        with:
          results_file: results.sarif
          results_format: sarif
          publish_results: true

      - name: Upload artifact
        uses: actions/upload-artifact@v4
        with:
          name: SARIF file
          path: results.sarif
          retention-days: 5

      - name: Upload to code-scanning
        uses: github/codeql-action/upload-sarif@v3
        with:
          sarif_file: results.sarif
```

3. Pin all GitHub Action references to full commit SHAs before merging to maximize your Scorecard score.
4. Once the workflow completes on `main`, replace `OWNER/REPO` in [README.md](../README.md) to show your live OpenSSF Scorecard score.

---

## How to Activate OpenSSF Best Practices Badge

1. Sign in at [https://www.bestpractices.dev](https://www.bestpractices.dev).
2. Click **Get Your Badge Now** and enter your GitHub repository URL.
3. Complete the checklist items (many are already prepared: `SECURITY.md`, vulnerability reporting contact, build instructions, ProGuard rules, secret separation).
4. Copy the numeric `PROJECT_ID` from your project URL and update the badge snippet in `README.md`.

---

## Key SSF Controls Already Present in This Repo

| Control | Implementation |
| :--- | :--- |
| **Vulnerability Disclosure Policy** | [SECURITY.md](../SECURITY.md) with reporting email and SLA timeline |
| **No Hardcoded Secrets** | Server-only `.env` files, `secrets.ignoreList` in `app/build.gradle.kts`, `.gitignore` rules |
| **Safe Payment Handling** | Stripe-hosted Checkout / Connect onboarding; zero stored raw card or IBAN numbers |
| **HTTPS Transport Hardening** | [network_security_config.xml](../app/src/main/res/xml/network_security_config.xml) |
| **Release Hardening Rules** | [app/proguard-rules.pro](../app/proguard-rules.pro) & [docs/PROGUARD_R8.md](PROGUARD_R8.md) |
| **Dependency Transparency** | Version Catalog ([gradle/libs.versions.toml](../gradle/libs.versions.toml)), [server/package.json](../server/package.json), [backend/requirements.txt](../backend/requirements.txt) |
