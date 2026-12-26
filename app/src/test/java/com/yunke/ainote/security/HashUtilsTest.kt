package com.yunke.ainote.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HashUtilsTest {

    @Test
    fun `sha256 字符串稳定且小写十六进制`() {
        val hex = HashUtils.sha256Hex("abc")
        assertEquals(64, hex.length)
        assertEquals(hex, hex.lowercase())
        // 已知 SHA-256("abc") 摘要
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            hex,
        )
    }

    @Test
    fun `不同字符串摘要不同`() {
        assertNotEquals(HashUtils.sha256Hex("a"), HashUtils.sha256Hex("b"))
    }
}
