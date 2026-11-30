package com.tailorbook.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.tailorbook.app.R
import com.tailorbook.app.domain.PhoneValidator

/**
 * Opens the phone dialler or WhatsApp. Tailor Book itself sends nothing:
 * the dialler or WhatsApp app does the calling/sending.
 */
object Contact {
    /** Opens the dialler with the number filled in (no CALL permission needed). */
    fun call(context: Context, phone: String) {
        open(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + PhoneValidator.normalize(phone).orEmpty().ifEmpty { phone })))
    }

    /** Opens a WhatsApp chat with the customer, with an optional ready-made message. */
    fun whatsApp(context: Context, phone: String, message: String? = null) {
        val digits = PhoneValidator.normalize(phone)?.let { PhoneValidator.digitsOnly(it) } ?: phone.filter(Char::isDigit)
        val url = buildString {
            append("https://wa.me/").append(digits)
            if (!message.isNullOrBlank()) append("?text=").append(Uri.encode(message))
        }
        open(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun open(context: Context, intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            Toast.makeText(context, R.string.no_app_found, Toast.LENGTH_LONG).show()
        }
    }
}
