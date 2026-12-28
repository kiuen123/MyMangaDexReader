package com.example.mymangadexreader.data.secret

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class SecretBackupKey(val salt: ByteArray, val key: ByteArray)

class SecretBackupException(message: String) : Exception(message)

object SecretBackupCrypto {
    private const val FORMAT = "mdx-vault"
    private const val VERSION = 1
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val KDF_ITERATIONS = 210_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private val AAD = "$FORMAT:$VERSION".toByteArray(Charsets.UTF_8)

    private const val ERROR_WRONG_FORMAT = "File này không phải bản sao lưu mã hóa"
    private const val ERROR_WRONG_PASSWORD_OR_CORRUPT = "Sai mật khẩu hoặc file bị hỏng"

    private val secureRandom = SecureRandom()
    private val gson = Gson()

    fun deriveKey(password: String, salt: ByteArray = randomSalt()): SecretBackupKey {
        val spec = PBEKeySpec(password.toCharArray(), salt, KDF_ITERATIONS, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            val keyBytes = factory.generateSecret(spec).encoded
            SecretBackupKey(salt = salt.copyOf(), key = keyBytes)
        } finally {
            spec.clearPassword()
        }
    }

    fun encrypt(plain: String, key: SecretBackupKey): String {
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.key, "AES"),
            GCMParameterSpec(TAG_BITS, iv)
        )
        cipher.updateAAD(AAD)
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))

        val encoder = Base64.getEncoder()
        val envelope = JsonObject().apply {
            addProperty("format", FORMAT)
            addProperty("v", VERSION)
            addProperty("salt", encoder.encodeToString(key.salt))
            addProperty("iv", encoder.encodeToString(iv))
            addProperty("data", encoder.encodeToString(ciphertext))
        }
        return gson.toJson(envelope)
    }

    /** Ném [SecretBackupException] khi sai mật khẩu, sai định dạng hoặc file bị sửa. */
    fun decrypt(file: String, password: String): String {
        val json = try {
            val parsed = JsonParser.parseString(file)
            if (!parsed.isJsonObject) throw SecretBackupException(ERROR_WRONG_FORMAT)
            parsed.asJsonObject
        } catch (e: SecretBackupException) {
            throw e
        } catch (_: Exception) {
            throw SecretBackupException(ERROR_WRONG_FORMAT)
        }

        val format = json.get("format")?.takeIf { it.isJsonPrimitive }?.asString
        val version = json.get("v")?.takeIf { it.isJsonPrimitive }?.let {
            runCatching { it.asInt }.getOrNull()
        }
        if (format != FORMAT || version != VERSION) {
            throw SecretBackupException(ERROR_WRONG_FORMAT)
        }

        val decoder = Base64.getDecoder()
        val salt = try {
            decoder.decode(json.get("salt")?.asString ?: throw SecretBackupException(ERROR_WRONG_FORMAT))
        } catch (e: SecretBackupException) {
            throw e
        } catch (_: Exception) {
            throw SecretBackupException(ERROR_WRONG_FORMAT)
        }
        val iv = try {
            decoder.decode(json.get("iv")?.asString ?: throw SecretBackupException(ERROR_WRONG_FORMAT))
        } catch (e: SecretBackupException) {
            throw e
        } catch (_: Exception) {
            throw SecretBackupException(ERROR_WRONG_FORMAT)
        }
        val data = try {
            decoder.decode(json.get("data")?.asString ?: throw SecretBackupException(ERROR_WRONG_FORMAT))
        } catch (e: SecretBackupException) {
            throw e
        } catch (_: Exception) {
            throw SecretBackupException(ERROR_WRONG_FORMAT)
        }

        if (salt.size != SALT_BYTES || iv.size != IV_BYTES || data.isEmpty()) {
            throw SecretBackupException(ERROR_WRONG_FORMAT)
        }

        return try {
            val derived = deriveKey(password, salt)
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(derived.key, "AES"),
                GCMParameterSpec(TAG_BITS, iv)
            )
            cipher.updateAAD(AAD)
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: Exception) {
            throw SecretBackupException(ERROR_WRONG_PASSWORD_OR_CORRUPT)
        }
    }

    private fun randomSalt(): ByteArray = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
}
