# Google Pay & Wallet Developer MCP Server

This repository includes configuration files for the official **Google Pay & Wallet Developer Model Context Protocol (MCP) server**, allowing AI coding assistants and IDEs to search official documentation, inspect merchant accounts, check Google Pay integration status, and browse Google Wallet issuer data.

- **Endpoint:** `https://paydeveloper.googleapis.com/mcp`
- **Google Cloud API:** `paydeveloper.googleapis.com`
- **IAM Role Required:** `roles/mcp.toolUser` (MCP Tool User)
- **Authentication:** OAuth 2.0 (never use static API keys or commit secrets)

---

## Included Config Files

| File | Purpose |
| :--- | :--- |
| [`.mcp.json`](../.mcp.json) | Standard remote HTTP MCP config using env-var placeholders for OAuth credentials |
| [`.vscode/mcp.json`](../.vscode/mcp.json) | VS Code MCP server definition |

---

## One-Time Google Cloud Setup

1. Select or create your Google Cloud project and enable the API:
   ```bash
   gcloud services enable paydeveloper.googleapis.com
   ```
2. Grant your account the **MCP Tool User** role (`roles/mcp.toolUser`) on that project in **IAM & Admin**.
3. Open **Google Auth Platform** → **Clients** and create an OAuth 2.0 Client ID (Web or Desktop app depending on your MCP client).
4. Configure these official OAuth 2.0 scopes:
   - `https://www.googleapis.com/auth/paydeveloper.merchant` (manage Google Pay merchant data)
   - `https://www.googleapis.com/auth/paydeveloper.issuer.readonly` (read Google Wallet issuer data)
5. Export your credentials locally in your shell or MCP client settings (**do not commit them or put them in `.env.example` / Android `BuildConfig`**):
   ```bash
   export GOOGLE_PAY_OAUTH_CLIENT_ID="your-client-id"
   export GOOGLE_PAY_OAUTH_CLIENT_SECRET="your-client-secret"
   ```

---

## Connecting Clients

- **VS Code:** Open the repository; VS Code automatically reads `.vscode/mcp.json` and prompts you to authenticate over OAuth when starting the `google-pay-wallet-developer` server.
- **Cursor / Claude / Custom MCP Connectors:** Add a remote HTTP MCP server with URL `https://paydeveloper.googleapis.com/mcp`, then supply your OAuth Client ID and Client Secret in the connector's advanced settings.

---

## Available MCP Tools

- `search_documentation` — Retrieval-augmented search over official Google Pay & Wallet documentation and code samples.
- `list_merchants` — List Google Pay merchant accounts accessible to the authenticated user.
- `list_google_pay_integrations` — Inspect status and configuration of Google Pay integrations for a merchant ID.
- `create_google_pay_integration` / `update_google_pay_integration` — Create or update web/app Google Pay integrations.
- Google Wallet issuer & pass class inspection tools (read-only via `paydeveloper.issuer.readonly`).
