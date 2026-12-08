package qeruiop.dsh.token

import android.content.Context

/**
 * 凭据持久化：把 GitHub App 的 app_id / installation_id / 私钥 PEM 存进
 * 应用私有 SharedPreferences（MODE_PRIVATE）。
 *
 * 安全提示：SharedPreferences 虽为应用私有，但并非加密存储（root/备份可读）。
 * 如需更强保护，后续可改用 EncryptedSharedPreferences 或 Keystore 加密。
 */
class CredentialStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var appId: String
        get() = prefs.getString(KEY_APP_ID, "") ?: ""
        set(v) = prefs.edit().putString(KEY_APP_ID, v.trim()).apply()

    var installationId: String
        get() = prefs.getString(KEY_INSTALLATION_ID, "") ?: ""
        set(v) = prefs.edit().putString(KEY_INSTALLATION_ID, v.trim()).apply()

    var privateKeyPem: String
        get() = prefs.getString(KEY_PRIVATE_KEY, "") ?: ""
        set(v) = prefs.edit().putString(KEY_PRIVATE_KEY, v).apply()

    /** 用户为每个权限选择的值：perm -> "none"/"read"/"write"（以 JSON 存储）。 */
    var permissions: Map<String, String>
        get() {
            val s = prefs.getString(KEY_PERMISSIONS, "") ?: ""
            if (s.isBlank()) return emptyMap()
            val root = Json.parse(s) as? Map<*, *> ?: return emptyMap()
            val out = LinkedHashMap<String, String>()
            for ((k, v) in root) {
                if (k is String && v is String) out[k] = v
            }
            return out
        }
        set(v) = prefs.edit().putString(KEY_PERMISSIONS, Json.dumps(v)).apply()

    /** 探测得到的“安装已开放权限”表：perm -> "read"/"write"（以 JSON 存储）。 */
    var grantedPermissions: Map<String, String>
        get() {
            val s = prefs.getString(KEY_GRANTED, "") ?: ""
            if (s.isBlank()) return emptyMap()
            val root = Json.parse(s) as? Map<*, *> ?: return emptyMap()
            val out = LinkedHashMap<String, String>()
            for ((k, v) in root) {
                if (k is String && v is String) out[k] = v
            }
            return out
        }
        set(v) = prefs.edit().putString(KEY_GRANTED, Json.dumps(v)).apply()

    /** 生成 Token 后是否自动复制到剪贴板（默认开启）。 */
    var autoCopyToken: Boolean
        get() = prefs.getBoolean(KEY_AUTO_COPY, true)
        set(v) = prefs.edit().putBoolean(KEY_AUTO_COPY, v).apply()

    /** 令牌库后台清理间隔（天）：0=关闭自动清理，默认 1 天。只清理已过期记录。 */
    var cleanupIntervalDays: Int
        get() = prefs.getInt(KEY_CLEANUP_DAYS, 1)
        set(v) = prefs.edit().putInt(KEY_CLEANUP_DAYS, v).apply()

    fun save(appId: String, installationId: String, privateKeyPem: String) {
        prefs.edit()
            .putString(KEY_APP_ID, appId.trim())
            .putString(KEY_INSTALLATION_ID, installationId.trim())
            .putString(KEY_PRIVATE_KEY, privateKeyPem.trim())
            .apply()
    }

    fun isComplete(): Boolean =
        appId.isNotBlank() && installationId.isNotBlank() && privateKeyPem.isNotBlank()

    /** 调试模式：记录令牌相关请求到文件（默认关闭）。 */
    var debugEnabled: Boolean
        get() = prefs.getBoolean(KEY_DEBUG_ENABLED, false)
        set(v) = prefs.edit().putBoolean(KEY_DEBUG_ENABLED, v).apply()

    /** 调试日志是否脱敏（默认开启）。 */
    var debugRedact: Boolean
        get() = prefs.getBoolean(KEY_DEBUG_REDACT, true)
        set(v) = prefs.edit().putBoolean(KEY_DEBUG_REDACT, v).apply()

    fun clear() = prefs.edit().clear().apply()

    companion object {
        private const val PREFS_NAME = "token_broker_prefs"
        private const val KEY_APP_ID = "app_id"
        private const val KEY_INSTALLATION_ID = "installation_id"
        private const val KEY_PRIVATE_KEY = "private_key_pem"
        private const val KEY_PERMISSIONS = "permissions"
        private const val KEY_GRANTED = "granted_permissions"
        private const val KEY_AUTO_COPY = "auto_copy_token"
        private const val KEY_CLEANUP_DAYS = "cleanup_interval_days"
        private const val KEY_DEBUG_ENABLED = "debug_enabled"
        private const val KEY_DEBUG_REDACT = "debug_redact"
    }
}
