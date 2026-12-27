"""All customer-facing text lives here, so the model can never promise anything."""
OPENING = {
    "CUSTOMER_NOT_REACHABLE": "We could not reach you for delivery. Which day and slot (morning, afternoon, evening) suits you? Available: {dates}.",
    "FUTURE_DELIVERY_REQUESTED": "You asked for a later delivery. Which day and slot (morning, afternoon, evening) suits you? Available: {dates}.",
    "COD_NOT_READY": "Your cash-on-delivery order could not be delivered. Would you like another delivery slot, or to switch to prepaid? Available: {dates}.",
    "ADDRESS_ISSUE": "We had trouble finding your address. Please send house/street, landmark, city and 6-digit pincode.",
    "CUSTOMER_REFUSED": "We were told the order was refused. Do you want us to return it? Reply YES to confirm.",
}
