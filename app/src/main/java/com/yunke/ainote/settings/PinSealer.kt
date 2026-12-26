package com.yunke.ainote.settings

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 口令本地封装：生成设备绑定的随机 AES-256 主密钥存私有文件，
 * 用它把应用锁口令密封成密文，供单条笔记加密时还原口令派生密钥。
 * 主密钥不落共享配置、不随备份导出；密文格式 `v1.<ivB64>.<blobB64>`。
 */
object PinSealer {
    private const val PREFIX = "v1"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_FILE = "pin_master.key"

    private fun masterKey(context: Context): SecretKey {
        val dir = context.filesDir
        val file = java.io.File(dir, KEY_FILE)
        if (file.exists() && file.length() >= 32) {
            val raw = file.readBytes()
            return SecretKeySpec(raw, "AES")
        }
        val gen = KeyGenerator.getInstance("AES").apply { init(256) }
        val key = gen.generateKey()
        file.parentFile?.mkdirs()
        file.writeBytes(key.encoded)
        return key
    }

    /** 密封口令；context 用于定位私有主密钥文件。 */
    fun seal(context: Context, plain: String): String {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, masterKey(context), GCMParameterSpec(TAG_BITS, iv))
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return listOf(PREFIX, iv.b64(), sealed.b64()).joinToString(".")
    }

    /** 判断字符串是否为本密封格式（供旧明文迁移判定）。 */
    fun isSealed(blob: String?): Boolean {
        if (blob == null) return false
        val parts = blob.split(".")
        return parts.size == 3 && parts[0] == PREFIX
    }

    /** 解密封装；失败返回 null。 */
    fun unseal(context: Context, blob: String): String? {
        val parts = blob.split(".")
        if (parts.size != 3 || parts[0] != PREFIX) return null
        val iv = parts[1].b64() ?: return null
        val sealed = parts[2].b64() ?: return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, masterKey(context), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(sealed), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun ByteArray.b64(): String = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun String.b64(): ByteArray? = runCatching { Base64.decode(this, Base64.NO_WRAP) }.getOrNull()
}
