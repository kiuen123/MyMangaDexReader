package com.example.mymangadexreader

import com.example.mymangadexreader.data.secret.SecretBackupCrypto
import com.example.mymangadexreader.data.secret.SecretBackupException
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.Base64

class SecretBackupTest {

    @Test
    fun `encrypt and decrypt round trips Vietnamese text`() {
        val plain = """{"title":"Truyện bí mật tiếng Việt — dấu trang đặc biệt 123"}"""
        val key = SecretBackupCrypto.deriveKey("mat-khau-manh-123")

        val encrypted = SecretBackupCrypto.encrypt(plain, key)
        val decrypted = SecretBackupCrypto.decrypt(encrypted, "mat-khau-manh-123")

        assertEquals(plain, decrypted)
        assertFalse(encrypted.contains("Truyện bí mật"))
        assertFalse(encrypted.contains("dấu trang"))
    }

    @Test
    fun `encrypting the same text twice uses a fresh iv and ciphertext`() {
        val plain = """{"hello":"secret world"}"""
        val key = SecretBackupCrypto.deriveKey("same-password")

        val first = JsonParser.parseString(SecretBackupCrypto.encrypt(plain, key)).asJsonObject
        val second = JsonParser.parseString(SecretBackupCrypto.encrypt(plain, key)).asJsonObject

        assertNotEquals(first.get("iv").asString, second.get("iv").asString)
        assertNotEquals(first.get("data").asString, second.get("data").asString)
    }

    @Test
    fun `wrong password throws SecretBackupException`() {
        val key = SecretBackupCrypto.deriveKey("correct-password")
        val encrypted = SecretBackupCrypto.encrypt("nội dung riêng tư", key)

        assertThrows(SecretBackupException::class.java) {
            SecretBackupCrypto.decrypt(encrypted, "wrong-password")
        }
    }

    @Test
    fun `flipping one byte of ciphertext throws SecretBackupException`() {
        val key = SecretBackupCrypto.deriveKey("correct-password")
        val json = JsonParser.parseString(SecretBackupCrypto.encrypt("nội dung riêng tư", key)).asJsonObject
        val dataBytes = Base64.getDecoder().decode(json.get("data").asString)
        dataBytes[0] = (dataBytes[0].toInt() xor 0x01).toByte()
        json.addProperty("data", Base64.getEncoder().encodeToString(dataBytes))

        assertThrows(SecretBackupException::class.java) {
            SecretBackupCrypto.decrypt(json.toString(), "correct-password")
        }
    }

    @Test
    fun `plain json and unsupported version throw SecretBackupException`() {
        assertThrows(SecretBackupException::class.java) {
            SecretBackupCrypto.decrypt("""{"version":2,"historyEntries":[]}""", "any-password")
        }

        val key = SecretBackupCrypto.deriveKey("correct-password")
        val json = JsonParser.parseString(SecretBackupCrypto.encrypt("secret", key)).asJsonObject
        json.addProperty("v", 2)
        assertThrows(SecretBackupException::class.java) {
            SecretBackupCrypto.decrypt(json.toString(), "correct-password")
        }
    }
}
