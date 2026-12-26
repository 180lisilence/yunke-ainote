package com.yunke.ainote.security

import java.io.File
import java.security.MessageDigest

/**
 * 统一摘要工具：文件 / 字符串 SHA-256 十六进制小写。
 * 各模块（模型校验、更新包校验、备份/bundle 校验和）复用此处，避免重复实现。
 */
object HashUtils {

    /** 字符串 UTF-8 摘要，返回小写十六进制。 */
    fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** 文件摘要，流式读取避免大文件整包入内存。 */
    fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1048576)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
