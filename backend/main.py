import os
from typing import Optional
from urllib.parse import urlparse

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel
from stripe import StripeClient, StripeError

app = FastAPI(title="Oistars Billing Stripe Checkout API")

ALLOWED_MODES = {"payment", "subscription"}
INTEGRATION_IDENTIFIER = "web_checkout_qzvtkmra"


class CheckoutSessionRequest(BaseModel):
    mode: Optional[str] = "payment"
    invoiceId: Optional[str] = None
    invoiceNumber: Optional[str] = None


def _get_validated_app_url() -> str:
    raw = os.environ.get("APP_URL", "").strip().rstrip("/")
    parsed = urlparse(raw)
    if parsed.scheme not in {"http", "https"} or not parsed.netloc:
        raise HTTPException(
            status_code=500,
            detail="APP_URL must be configured with a valid http:// or https:// origin.",
        )
    return f"{parsed.scheme}://{parsed.netloc}"


def _get_stripe_client() -> StripeClient:
    secret_key = os.environ.get("STRIPE_SECRET_KEY", "").strip()
    if not secret_key or secret_key == "sk_test_...":
        raise HTTPException(
            status_code=500,
            detail="STRIPE_SECRET_KEY is not configured on the server.",
        )
    return StripeClient(secret_key)


@app.post("/create-checkout-session")
def create_checkout_session(payload: Optional[CheckoutSessionRequest] = None):
    client = _get_stripe_client()
    price_id = os.environ.get("STRIPE_PRICE_ID", "").strip()
    if not price_id or price_id == "price_...":
        raise HTTPException(
            status_code=500,
            detail="STRIPE_PRICE_ID is not configured on the server.",
        )

    app_url = _get_validated_app_url()
    requested_mode = (payload.mode if payload and payload.mode else "payment").strip().lower()
    mode = requested_mode if requested_mode in ALLOWED_MODES else "payment"

    params = {
        "mode": mode,  # "subscription" for monthly or yearly
        "line_items": [{"price": price_id, "quantity": 1}],
        "success_url": f"{app_url}/success?session_id={{CHECKOUT_SESSION_ID}}",
        "cancel_url": f"{app_url}/cancel",
        "integration_identifier": INTEGRATION_IDENTIFIER,
    }

    metadata = {}
    if payload and payload.invoiceId:
        metadata["invoice_id"] = payload.invoiceId.strip()[:64]
    if payload and payload.invoiceNumber:
        metadata["invoice_number"] = payload.invoiceNumber.strip()[:64]
    if metadata:
        params["metadata"] = metadata

    try:
        session = client.v1.checkout.sessions.create(params)
    except StripeError:
        raise HTTPException(
            status_code=500,
            detail="Unable to create Stripe Checkout Session. Check server logs and API keys.",
        )

    return {"url": session.url}
