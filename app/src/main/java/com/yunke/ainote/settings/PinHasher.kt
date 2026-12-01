package com.yunke.ainote.settings

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * 应用锁密码加盐哈希（PBKDF2WithHmacSHA256）。
 * 存储格式：`<saltHex>:<hashHex>`，不保存明文密码。
 */
object PinHasher {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    fun hash(plain: String): String {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(plain, salt)
        return salt.toHex() + ":" + hash.toHex()
    }

    fun verify(plain: String, stored: String): Boolean {
        val parts = stored.split(":")
        if (parts.size != 2) return false
        val salt = parts[0].fromHex() ?: return false
        val expected = parts[1].fromHex() ?: return false
        val actual = pbkdf2(plain, salt)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun pbkdf2(plain: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(plain.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }

    private fun String.fromHex(): ByteArray? = runCatching {
        ByteArray(length / 2) { idx ->
            substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }.getOrNull()
}
