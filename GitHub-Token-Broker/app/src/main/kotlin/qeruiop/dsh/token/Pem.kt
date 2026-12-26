package qeruiop.dsh.token

import java.security.KeyFactory
import java.security.PrivateKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64

/**
 * PEM 私钥解析：同时支持
 *  - PKCS#1：-----BEGIN RSA PRIVATE KEY-----（内部包装成 PKCS#8 再交给 KeyFactory）
 *  - PKCS#8：-----BEGIN PRIVATE KEY-----
 * 行为对齐原脚本依赖的 PyJWT（两种格式都接受）。
 */
object Pem {

    fun loadPrivateKey(pem: String): PrivateKey {
        val (type, der) = parsePem(pem)
        val pkcs8 = when (type) {
            "RSA PRIVATE KEY" -> pkcs1ToPkcs8(der)
            "PRIVATE KEY" -> der
            "ENCRYPTED PRIVATE KEY" ->
                throw IllegalArgumentException("不支持带口令的加密私钥（ENCRYPTED PRIVATE KEY）。")
            else -> throw IllegalArgumentException("不支持的私钥类型: $type")
        }
        val kf = KeyFactory.getInstance("RSA")
        return kf.generatePrivate(PKCS8EncodedKeySpec(pkcs8))
    }

    private fun parsePem(pem: String): Pair<String, ByteArray> {
        val beginMarker = "-----BEGIN "
        val beginIdx = pem.indexOf(beginMarker)
        if (beginIdx < 0) throw IllegalArgumentException("不是有效的 PEM 私钥格式")
        val typeEnd = pem.indexOf("-----", beginIdx + beginMarker.length)
        if (typeEnd < 0) throw IllegalArgumentException("不是有效的 PEM 私钥格式")
        val type = pem.substring(beginIdx + beginMarker.length, typeEnd).trim()
        val bodyStart = typeEnd + 5
        val endMarker = "-----END $type-----"
        val endIdx = pem.indexOf(endMarker, bodyStart)
        if (endIdx < 0) throw IllegalArgumentException("PEM 私钥缺少结束标记: $endMarker")
        val body = pem.substring(bodyStart, endIdx)
        val der = try {
            Base64.getMimeDecoder().decode(body)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("PEM Base64 解码失败: ${e.message}")
        }
        return type to der
    }

    /**
     * 把 PKCS#1 的 RSAPrivateKey DER 包成 PKCS#8 PrivateKeyInfo：
     * PrivateKeyInfo ::= SEQUENCE {
     *   version            INTEGER 0,
     *   privateKeyAlgorithm AlgorithmIdentifier { rsaEncryption, NULL },
     *   privateKey         OCTET STRING
     * }
     */
    private fun pkcs1ToPkcs8(pkcs1: ByteArray): ByteArray {
        val algorithmId = byteArrayOf(
            0x30, 0x0d,
            0x06, 0x09,
            0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x01, 0x01, 0x01,
            0x05, 0x00
        )
        val version = byteArrayOf(0x02, 0x01, 0x00)
        val octet = derElement(0x04, pkcs1)
        val content = concat(version, algorithmId, octet)
        return derElement(0x30, content)
    }

    private fun derElement(tag: Int, content: ByteArray): ByteArray {
        val out = ArrayList<Byte>(content.size + 8)
        out.add(tag.toByte())
        for (b in derLength(content.size)) out.add(b)
        for (b in content) out.add(b)
        return out.toByteArray()
    }

    private fun derLength(len: Int): ByteArray {
        if (len < 0x80) return byteArrayOf(len.toByte())
        val bytes = ArrayList<Byte>()
        var v = len
        while (v > 0) { bytes.add(0, (v and 0xff).toByte()); v = v ushr 8 }
        val out = ByteArray(bytes.size + 1)
        out[0] = (0x80 or bytes.size).toByte()
        for (i in bytes.indices) out[i + 1] = bytes[i]
        return out
    }

    private fun concat(vararg arrs: ByteArray): ByteArray {
        var total = 0
        for (a in arrs) total += a.size
        val out = ByteArray(total)
        var pos = 0
        for (a in arrs) { System.arraycopy(a, 0, out, pos, a.size); pos += a.size }
        return out
    }
}
