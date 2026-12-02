package com.ruwano.launcher.core

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Salted PBKDF2 PIN verifier. The raw PIN is never stored; digits are normalised first so a PIN typed
 * with Arabic-Indic digits matches the same PIN typed with Latin digits.
 * Stored form: `iterations:saltBase64:hashBase64`.
 */
class PinHasher(
    private val iterations: Int = DEFAULT_ITERATIONS,
    private val random: SecureRandom = SecureRandom(),
) {
    companion object {
        const val DEFAULT_ITERATIONS = 120_000
        const val MAX_PIN_LENGTH = 16
        private const val SALT_BYTES = 16
        private const val KEY_BITS = 256
        private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    }

    /** Arabic-Indic and Extended Arabic-Indic digits to ASCII; everything else unchanged. */
    fun normalize(pin: String): String = buildString {
        for (c in pin) {
            append(
                when (c) {
                    in '٠'..'٩' -> '0' + (c - '٠')
                    in '۰'..'۹' -> '0' + (c - '۰')
                    else -> c
                },
            )
        }
    }

    /** A usable PIN is [LockEngine.MIN_PIN_LENGTH] to [MAX_PIN_LENGTH] ASCII digits after normalisation. */
    fun isValid(pin: String): Boolean {
        val n = normalize(pin)
        return n.length in LockEngine.MIN_PIN_LENGTH..MAX_PIN_LENGTH && n.all { it in '0'..'9' }
    }

    fun hash(pin: String): String {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val derived = derive(normalize(pin), salt, iterations)
        val b64 = Base64.getEncoder()
        return "$iterations:${b64.encodeToString(salt)}:${b64.encodeToString(derived)}"
    }

    fun verify(pin: String, stored: String): Boolean {
        val parts = stored.split(":")
        if (parts.size != 3) return false
        return try {
            val iter = parts[0].toInt()
            // A damaged or planted count must not make the check hang (it runs under the lock engine's lock).
            if (iter !in 1..MAX_STORED_ITER) return false
            val b64 = Base64.getDecoder()
            val salt = b64.decode(parts[1])
            val expected = b64.decode(parts[2])
            MessageDigest.isEqual(expected, derive(normalize(pin), salt, iter))
        } catch (expected: IllegalArgumentException) {
            // A stored value that is not this format never matches any PIN.
            false
        }
    }

    private fun derive(pin: String, salt: ByteArray, iter: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iter, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}

/** The highest iteration count a stored PIN hash may carry (eight times the default). */
private const val MAX_STORED_ITER = 1_000_000
