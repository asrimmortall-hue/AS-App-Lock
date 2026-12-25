package com.asapplock.core.crypto

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic helper for hashing and verifying PINs and recovery codes.
 *
 * Security properties:
 * - Uses PBKDF2WithHmacSHA256 with 120,000 iterations and a 16-byte random salt.
 * - Uses constant-time comparison (MessageDigest.isEqual) to mitigate timing side-channels.
 * - Never stores or logs plaintext PINs or recovery codes.
 */
object PinHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // unambiguous chars

    private val secureRandom = SecureRandom()

    data class HashedSecret(
        val hashBase64: String,
        val saltBase64: String
    )

    fun hashSecret(raw: String): HashedSecret {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val hash = deriveKey(raw.toCharArray(), salt)
        return HashedSecret(
            hashBase64 = Base64.getEncoder().encodeToString(hash),
            saltBase64 = Base64.getEncoder().encodeToString(salt)
        )
    }

    fun verifySecret(raw: String, expectedHashBase64: String, saltBase64: String): Boolean {
        if (raw.isEmpty() || expectedHashBase64.isEmpty() || saltBase64.isEmpty()) return false
        return try {
            val expectedHash = Base64.getDecoder().decode(expectedHashBase64)
            val salt = Base64.getDecoder().decode(saltBase64)
            val actualHash = deriveKey(raw.toCharArray(), salt)
            MessageDigest.isEqual(expectedHash, actualHash)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    /**
     * Generates a human-friendly 8-character recovery code formatted as XXXX-XXXX.
     * Callers must show this once to the user and store only its salted hash.
     */
    fun generateRecoveryCode(): String {
        val chars = CharArray(8) {
            RECOVERY_ALPHABET[secureRandom.nextInt(RECOVERY_ALPHABET.length)]
        }
        return "${String(chars, 0, 4)}-${String(chars, 4, 4)}"
    }

    /**
     * Normalizes user-entered recovery codes (strips spaces/dashes and uppercases).
     */
    fun normalizeRecoveryCode(input: String): String =
        input.trim().uppercase().replace("-", "").replace(" ", "")

    private fun deriveKey(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
