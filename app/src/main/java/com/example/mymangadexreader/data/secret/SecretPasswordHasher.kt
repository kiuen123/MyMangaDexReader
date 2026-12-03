package com.example.mymangadexreader.data.secret

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure JVM password hashing helper using PBKDF2WithHmacSHA256 and constant-time comparison.
 */
object SecretPasswordHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    private val secureRandom = SecureRandom()

    fun hashPassword(password: String): Pair<String, String> {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val hash = pbkdf2(password.toCharArray(), salt)
        val encoder = Base64.getEncoder()
        return encoder.encodeToString(salt) to encoder.encodeToString(hash)
    }

    fun verifyPassword(password: String, saltBase64: String, expectedHashBase64: String): Boolean {
        return try {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(saltBase64)
            val expectedHash = decoder.decode(expectedHashBase64)
            val actualHash = pbkdf2(password.toCharArray(), salt)
            MessageDigest.isEqual(actualHash, expectedHash)
        } catch (_: Exception) {
            false
        }
    }

    private fun pbkdf2(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
