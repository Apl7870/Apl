package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic utilities for offline authentication.
 * Passwords and master passcodes are never stored in plain text.
 * Uses PBKDF2WithHmacSHA256 (100,000 iterations) with per-record random salts
 * and constant-time comparison.
 */
object SecurityCrypto {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    // Pre-computed PBKDF2-HMAC-SHA256 verifier for initial owner setup lock
    private const val DEFAULT_MASTER_SALT_HEX = "3e03d26984969ffc232f6a1e99b58309"
    private const val DEFAULT_MASTER_HASH_HEX = "27cc2a9e63e47ff5f0bcd0dad86ea3c269848a0f21483ee1c3a98e64c1d2e498"

    private val secureRandom = SecureRandom()

    data class HashedSecret(
        val hashHex: String,
        val saltHex: String,
    )

    fun hashSecret(plain: String, existingSaltHex: String? = null): HashedSecret {
        val salt = if (existingSaltHex != null) {
            hexToBytes(existingSaltHex)
        } else {
            ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        }
        val spec = PBEKeySpec(plain.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(ALGORITHM)
        val derived = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return HashedSecret(
            hashHex = bytesToHex(derived),
            saltHex = bytesToHex(salt),
        )
    }

    fun verifySecret(plain: String, expectedHashHex: String, saltHex: String): Boolean {
        if (plain.isEmpty() || expectedHashHex.isBlank() || saltHex.isBlank()) return false
        return try {
            val computed = hashSecret(plain, saltHex)
            constantTimeEquals(hexToBytes(computed.hashHex), hexToBytes(expectedHashHex))
        } catch (_: Exception) {
            false
        }
    }

    fun verifyMasterPassword(
        candidate: String,
        customHashHex: String?,
        customSaltHex: String?,
    ): Boolean {
        val targetHash = if (!customHashHex.isNullOrBlank()) customHashHex else DEFAULT_MASTER_HASH_HEX
        val targetSalt = if (!customSaltHex.isNullOrBlank()) customSaltHex else DEFAULT_MASTER_SALT_HEX
        return verifySecret(candidate.trim(), targetHash, targetSalt)
    }

    fun generateSessionToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return bytesToHex(bytes)
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean =
        MessageDigest.isEqual(a, b)

    private fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val len = clean.length
        require(len % 2 == 0) { "Invalid hex length" }
        val result = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            result[i / 2] = ((Character.digit(clean[i], 16) shl 4) + Character.digit(clean[i + 1], 16)).toByte()
            i += 2
        }
        return result
    }
}
