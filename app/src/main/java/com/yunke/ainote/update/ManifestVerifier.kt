package com.yunke.ainote.update

import android.util.Base64
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * 清单验签：服务端用 RSA-2048 私钥对 manifest.json 做 SHA256withRSA 分离签名，
 * 客户端内置公钥验证。签名文件为 {manifestUrl}.sig，存放原始签名字节。
 */
object ManifestVerifier {

    private const val PUB_B64 =
        "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAmQMAij0rrH/94fG0IjuQ" +
            "kg5zyqNj8nwn8g4gh3mrzFiGO3tscSzomw1HJi/NPkJKUoPz2rk4EdGxNbrp+iZH" +
            "CCIGuHycu/ohnUwqq4k0Dayuzdv4W+gcDhsJ0Ave2OppOY3iNcr9BVCY/W2CS69e" +
            "DTLJx8d74LUe30XswngOT/Qtyc527AqV1H2x3f6XsVLHSj8jK8aYBGDac5SDIq6k" +
            "XGDpJiscubXCns/9ECAxNFq24o3RLiWfg/Q6TCw4x/Lq+fLFQ6PY+bR5Ew+mmFjh" +
            "Qvi5F99EBk0F9Z+kGWnS7OsYugxPaB/d+8FXRgrJ+J8UwmjiAM6HqgOLuPUGl2as" +
            "RwIDAQAB"

    fun verify(data: ByteArray, sig: ByteArray): Boolean {
        if (data.isEmpty() || sig.isEmpty()) return false
        return runCatching {
            val der = Base64.decode(PUB_B64, Base64.DEFAULT)
            val key: PublicKey = KeyFactory.getInstance("RSA")
                .generatePublic(X509EncodedKeySpec(der))
            val s = Signature.getInstance("SHA256withRSA")
            s.initVerify(key)
            s.update(data)
            s.verify(sig)
        }.getOrDefault(false)
    }
}
