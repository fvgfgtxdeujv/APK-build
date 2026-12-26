package qeruiop.dsh.token

import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** HTTP 响应：状态码 + 响应体文本。 */
class HttpResult(val status: Int, val body: String)

/** 非 2xx 时抛出，携带状态码与响应体，便于上层做 422 之类诊断。 */
class HttpStatusException(val result: HttpResult) : Exception("HTTP ${result.status}")

/**
 * Android 版极简 HTTP 客户端。
 *
 * 注意：原 JVM 工程用的是 java.net.http.HttpClient，这个 API 在 Android 上不存在，
 * 所以这里改用 HttpURLConnection。接口与用法保持一致：get / postJson，超时 15 秒。
 *
 * Android 禁止在主线程做网络请求，调用本类的代码必须放到后台线程（见 GitHubApi 的调用方）。
 */
object Http {
    private const val TIMEOUT_MS = 15_000

    fun get(url: String, headers: Map<String, String>): HttpResult =
        request("GET", url, headers, null)

    fun postJson(url: String, headers: Map<String, String>, body: String): HttpResult =
        request("POST", url, headers, body)

    fun delete(url: String, headers: Map<String, String>): HttpResult =
        request("DELETE", url, headers, null)

    private fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?
    ): HttpResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
        }
        var status = -1
        var text = ""
        var error: String? = null
        try {
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                conn.doOutput = true
                if (!headers.keys.any { it.equals("Content-Type", ignoreCase = true) }) {
                    conn.setRequestProperty("Content-Type", "application/json")
                }
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            status = conn.responseCode
            val stream: InputStream? =
                if (status in 200..299) conn.inputStream else conn.errorStream
            text = stream?.use { it.bufferedReader(Charsets.UTF_8).readText() } ?: ""
            return HttpResult(status, text)
        } catch (e: Exception) {
            error = e.toString()
            throw e
        } finally {
            DebugLogger.log(method, url, headers, body, status, text, error)
            conn.disconnect()
        }
    }
}
