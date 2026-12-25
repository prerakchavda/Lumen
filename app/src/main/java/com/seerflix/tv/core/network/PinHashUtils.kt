package com.seerflix.tv.core.network

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Salted PBKDF2 hashes of profile PINs, stored as `pbkdf2$iterations$salt$hash`. */
internal object PinHashUtils {
    private const val PREFIX = "pbkdf2$"
    private const val ITERATIONS = 100_000
    private const val MIN_ITERATIONS = 1_000
    private const val MAX_ITERATIONS = 1_000_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val HEX_RADIX = 16
    private val random = SecureRandom()

    fun hash(pin: String): String {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        return "$PREFIX$ITERATIONS$${salt.toHex()}$${derive(pin, salt, ITERATIONS).toHex()}"
    }

    /** A profile without a PIN ([pinHash] blank) accepts anything; an unreadable hash accepts nothing. */
    fun verify(pinHash: String?, enteredPin: String): Boolean = when {
        pinHash.isNullOrBlank() -> true
        pinHash.startsWith(PREFIX) -> verifyPbkdf2(pinHash.removePrefix(PREFIX), enteredPin)
        // Legacy unsalted SHA-256 hex support for profiles created before 0.9.18.
        else -> pinHash.fromHexOrNull()?.let { expected ->
            val actual = MessageDigest.getInstance("SHA-256").digest(enteredPin.toByteArray(Charsets.UTF_8))
            MessageDigest.isEqual(expected, actual)
        } ?: false
    }

    private fun verifyPbkdf2(encoded: String, enteredPin: String): Boolean {
        val fields = encoded.split('$').takeIf { it.size == FIELD_COUNT } ?: return false
        val (iterationsField, saltField, hashField) = fields
        val iterations = iterationsField.toIntOrNull()?.takeIf { it in MIN_ITERATIONS..MAX_ITERATIONS }
        val salt = saltField.fromHexOrNull()
        val expected = hashField.fromHexOrNull()
        return iterations != null && salt != null && expected != null &&
            MessageDigest.isEqual(expected, derive(enteredPin, salt, iterations))
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private const val FIELD_COUNT = 3

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.fromHexOrNull(): ByteArray? {
        val isHex = isNotEmpty() && length % 2 == 0 && all { Character.digit(it, HEX_RADIX) >= 0 }
        return if (isHex) chunked(2) { it.toString().toInt(HEX_RADIX).toByte() }.toByteArray() else null
    }
}
