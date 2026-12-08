package qeruiop.dsh.token

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 调试日志：当设置里打开“调试模式”时，把每次令牌相关 HTTP 请求的
 * 请求方法 / URL / 请求头 / 请求体 / 状态码 / 响应体保存到外部私有目录
 * （Android/data/<包名>/files/debug/token-flow.log），便于导出排查。
 *
 * - 默认关闭；脱敏默认开启。
 * - 脱敏时隐藏：Authorization、App JWT、ghs_ 令牌、私钥、client secret，
 *   以及 JSON 里 token / private_key / client_secret / authorization 字段的值。
 */
object DebugLogger {

    @Volatile
    private var logFile: File? = null

    /** 是否记录（来自设置开关，默认关闭）。 */
    @Volatile
    var enabled: Boolean = false

    /** 是否脱敏（来自设置开关，默认开启）。 */
    @Volatile
    var redact: Boolean = true

    private val lock = Any()
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    /** 在 Application.onCreate 里调用一次，确定日志目录。 */
    fun init(context: Context) {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(base, "debug")
        if (!dir.exists()) dir.mkdirs()
        logFile = File(dir, "token-flow.log")
    }

    /** 同步开关状态。 */
    fun update(enabled: Boolean, redact: Boolean) {
        this.enabled = enabled
        this.redact = redact
    }

    /** 当前日志文件路径，供设置界面展示。 */
    fun logPath(): String = logFile?.absolutePath ?: "(未初始化)"

    /**
     * 记录一次请求/响应。未开启调试时直接返回，不产生任何 IO。
     */
    fun log(
        method: String,
        url: String,
        headers: Map<String, String>,
        requestBody: String?,
        status: Int,
        responseBody: String?,
        error: String?
    ) {
        if (!enabled) return
        val file = logFile ?: return
        val sb = StringBuilder()
        sb.append("==== ").append(stamp.format(Date())).append(" ====\n")
        sb.append(method).append(' ').append(url).append('\n')
        sb.append("[request headers]\n")
        for ((k, v) in headers) sb.append(k).append(": ").append(v).append('\n')
        sb.append("[request body]\n").append(requestBody ?: "(empty)").append('\n')
        sb.append("[response status] ").append(status).append('\n')
        sb.append("[response body]\n").append(responseBody ?: "(empty)").append('\n')
        if (error != null) sb.append("[error] ").append(error).append('\n')
        sb.append('\n')
        val text = if (redact) redactText(sb.toString()) else sb.toString()
        synchronized(lock) {
            try {
                file.appendText(text)
            } catch (_: Exception) {
                // 写日志失败不能影响主流程
            }
        }
    }

    private val pemRegex =
        Regex("-----BEGIN[^-]*PRIVATE KEY-----[\\s\\S]*?-----END[^-]*PRIVATE KEY-----")
    private val jwtRegex = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")
    private val tokenRegex = Regex("ghs_[A-Za-z0-9_.]+")
    private val bearerRegex = Regex("(?i)(Bearer\\s+)\\S+")
    private val jsonSecretRegex = Regex(
        "(?i)(\"(?:[A-Za-z0-9_]*token[A-Za-z0-9_]*|private_key|client_secret|authorization)\"\\s*:\\s*\")[^\"]*(\")"
    )

    /** 对整段文本做脱敏，屏蔽敏感字段的原值。 */
    fun redactText(text: String): String {
        var s = text
        s = pemRegex.replace(s, "***REDACTED_PRIVATE_KEY***")
        s = jwtRegex.replace(s, "***REDACTED_JWT***")
        s = tokenRegex.replace(s, "***REDACTED_TOKEN***")
        s = bearerRegex.replace(s) { m -> m.groupValues[1] + "***REDACTED***" }
        s = jsonSecretRegex.replace(s) { m ->
            m.groupValues[1] + "***REDACTED***" + m.groupValues[2]
        }
        return s
    }
}
