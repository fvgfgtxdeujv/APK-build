package qeruiop.dsh.token

import java.nio.charset.StandardCharsets
import java.security.PrivateKey
import java.security.Signature
import java.util.Base64

/**
 * RS256 JWT 生成，行为对齐 PyJWT：
 *  - header {"alg":"RS256","typ":"JWT"}
 *  - payload 顺序 iat / exp / iss
 *  - iat = now-30，exp = now+540（跨度 570 秒 < 600 秒上限）
 */
object Jwt {

    private fun b64url(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun generate(appId: String, privateKeyPem: String): String {
        val key: PrivateKey = Pem.loadPrivateKey(privateKeyPem)
        val now = System.currentTimeMillis() / 1000
        val header = "{\"alg\":\"RS256\",\"typ\":\"JWT\"}"
        val payload = "{\"iat\":${now - 30},\"exp\":${now + 540},\"iss\":\"${jsonEscape(appId)}\"}"
        val signingInput = b64url(header.toByteArray(StandardCharsets.UTF_8)) + "." +
                b64url(payload.toByteArray(StandardCharsets.UTF_8))
        val sig = Signature.getInstance("SHA256withRSA")
        sig.initSign(key)
        sig.update(signingInput.toByteArray(StandardCharsets.UTF_8))
        return signingInput + "." + b64url(sig.sign())
    }

    private fun jsonEscape(s: String): String {
        val sb = StringBuilder()
        for (c in s) when (c) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> sb.append(c)
        }
        return sb.toString()
    }
}
