package com.tailorbook.app.domain

import java.security.MessageDigest
import java.security.SecureRandom

/** Salted SHA-256 for the 4-digit app PIN. The PIN itself is never stored. */
object PinHasher {
    fun newSalt(): String {
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return bytes.toHex()
    }

    fun hash(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var data = (salt + ":" + pin).toByteArray()
        // A few thousand rounds slow down guessing if the settings file is ever copied.
        repeat(5000) { data = md.digest(data) }
        return data.toHex()
    }

    fun verify(pin: String, salt: String, expectedHash: String): Boolean =
        MessageDigest.isEqual(hash(pin, salt).toByteArray(), expectedHash.toByteArray())

    fun isValidPin(pin: String): Boolean = pin.length == 4 && pin.all { it.isDigit() }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
