const appearance = {
  theme: "stripe",
  inputs: "spaced",
  labels: "auto",
  variables: {
    borderRadius: "4px",
    colorBackground: "#ffffff",
    colorDanger: "#df1b41",
    colorPrimary: "#0570de",
    colorSuccess: "#00c853",
    colorText: "#30313d",
    fontFamily: "default",
    fontSizeBase: "16px",
    spacingUnit: "4px",
  },
};

function showBanner(message, type) {
  const banner = document.getElementById("status-banner");
  if (!banner) return;
  banner.textContent = message;
  banner.className = `status-banner ${type}`;
}

async function initializeCheckout() {
  const token = new URLSearchParams(window.location.search).get("token") || "";

  const summary = document.getElementById("invoice-summary");
  try {
    const res = await fetch(`/api/invoices/${encodeURIComponent(token)}`);
    const invoice = await res.json();
    if (!res.ok) throw new Error(invoice.error);
    const amount = new Intl.NumberFormat(undefined, {
      style: "currency",
      currency: invoice.currency.toUpperCase(),
    }).format(invoice.amountMinor / 100);
    if (summary) {
      summary.textContent = `Invoice ${invoice.invoiceNumber}: ${amount} (${invoice.interval || "one-time"})`;
    }
    if (invoice.paid) {
      showBanner("This invoice is already paid.", "error");
      return;
    }
  } catch (err) {
    showBanner(err.message || "Invoice link is not valid.", "error");
    return;
  }

  let publishableKey;
  try {
    const configRes = await fetch("/api/config");
    const configData = await configRes.json();
    if (!configRes.ok || !configData.publishableKey) {
      showBanner(
        configData.error || "Stripe publishable key is missing. See STRIPE_INTEGRATION_TODO.md.",
        "error"
      );
      return;
    }
    publishableKey = configData.publishableKey;
  } catch {
    showBanner("Unable to load Stripe configuration from the server.", "error");
    return;
  }

  // Create an instance of Stripe on your Checkout Page.
  const stripe = window.Stripe(publishableKey);

  // Fetch the client secret from your server and initialize the Checkout instance.
  const clientSecret = fetch("/api/create-checkout-session", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ token }),
  })
    .then(async (response) => {
      const json = await response.json();
      if (!response.ok || !json.client_secret) {
        throw new Error(json.error || "Unable to start checkout session.");
      }
      return json.client_secret;
    });

  clientSecret.catch((err) => {
    showBanner(err.message || "Unable to create Checkout Session.", "error");
  });

  const checkout = stripe.initCheckoutFormSdk({
    clientSecret,
    appearance,
  });

  // Create and mount the Embedded form.
  const checkoutForm = checkout.createForm({ layout: "expanded" });
  checkoutForm.mount("#checkout-form");

  const loadActionsResult = await checkout.loadActions();
  if (loadActionsResult.type === "success") {
    checkoutForm.on("confirm", async (event) => {
      try {
        await loadActionsResult.actions.confirm({ formConfirmEvent: event });
      } catch (error) {
        showBanner("Payment confirmation failed. Please check your details and try again.", "error");
      }
    });
  } else {
    showBanner("Unable to initialize checkout actions. Please refresh and try again.", "error");
  }
}

initializeCheckout();
