package com.yunke.ainote.security

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 本地对称加密工具（AES-256/GCM）。
 *
 * 用途：
 * - 加密备份：由用户口令经 PBKDF2 派生密钥，密文随盐与随机 nonce 一起落盘；
 * - 单条笔记加密：以应用锁口令（或笔记口令）派生密钥，密文存正文。
 *
 * 存储格式（Base64）：`v1.<saltB64>.<nonceB64>.<cipherB64>`；不保存口令明文。
 */
object Crypto {
    private const val KEY_BITS = 256
    private const val ITERATIONS = 150_000
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val PREFIX = "v1"

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    /** 用口令加密 UTF-8 明文，返回自描述的 Base64 密文串；失败抛异常。 */
    fun encrypt(plain: String, password: String): String {
        require(password.isNotBlank()) { "加密口令不能为空" }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val nonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(GCM_TAG_BITS, nonce))
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return listOf(
            PREFIX,
            salt.toB64(),
            nonce.toB64(),
            sealed.toB64(),
        ).joinToString(".")
    }

    /** 解密 [blob]；口令错误或被篡改时返回 null（GCM 认证失败）。 */
    fun decrypt(blob: String, password: String): String? {
        val parts = blob.split(".")
        if (parts.size != 4 || parts[0] != PREFIX) return null
        val salt = parts[1].fromB64() ?: return null
        val nonce = parts[2].fromB64() ?: return null
        val sealed = parts[3].fromB64() ?: return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(GCM_TAG_BITS, nonce))
            String(cipher.doFinal(sealed), Charsets.UTF_8)
        }.getOrNull()
    }

    /** 判断一条笔记/备份密文是否为本地加密格式。 */
    fun isEncryptedBlob(text: String?): Boolean {
        if (text == null) return false
        val parts = text.split(".")
        return parts.size == 4 && parts[0] == PREFIX
    }

    private fun ByteArray.toB64(): String =
        Base64.encodeToString(this, Base64.NO_WRAP)

    private fun String.fromB64(): ByteArray? =
        runCatching { Base64.decode(this, Base64.NO_WRAP) }.getOrNull()
}
