package com.example.data

object StoreConfig {
    const val STORE_URL = "https://laketomart.com/"
    const val STORE_HOST = "laketomart.com"
    const val WHATSAPP_DIGITS = "919123561239"
    const val PHONE_DISPLAY = "+91 91235 61239"
    const val PHONE_URI = "tel:+919123561239"
    const val ADDRESS_ENGLISH = "Keelapalaiyam, Pattukkottai, Tamil Nadu, India"
    const val MAPS_QUERY = "Keelapalaiyam, Pattukkottai, Tamil Nadu, India"

    // Payment gateways & checkout providers that may load inside the store checkout flow over HTTPS
    val TRUSTED_CHECKOUT_HOST_SUFFIXES = listOf(
        "laketomart.com",
        "razorpay.com",
        "cashfree.com",
        "payu.in",
        "paytm.in",
        "phonepe.com",
        "billdesk.com",
        "ccavenue.com",
        "instamojo.com",
        "stripe.com",
        "paypal.com"
    )

    val ALLOWED_EXTERNAL_SCHEMES = setOf(
        "tel",
        "mailto",
        "geo",
        "upi",
        "whatsapp",
        "tez",
        "phonepe",
        "paytmmp",
        "gpay"
    )
}
