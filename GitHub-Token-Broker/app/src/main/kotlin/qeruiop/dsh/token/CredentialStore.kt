package qeruiop.dsh.token

import android.content.Context

/**
 * 单个 GitHub App 账户（一套 app_id / installation_id / 私钥 + 该账户自己的权限选择等）。
 */
data class Account(
    val id: String,
    var label: String,
    var appId: String,
    var installationId: String,
    var privateKeyPem: String,
    var permissions: MutableMap<String, String> = LinkedHashMap(),
    var grantedPermissions: MutableMap<String, String> = LinkedHashMap(),
    var lastRepos: MutableList<String> = ArrayList()
)

/**
 * 凭据持久化（支持多账户）：
 *  - 账户列表存 SharedPreferences（应用私有）；
 *  - 当前账户的 appId / installationId / 私钥 / 权限选择 / 探测结果 / 上次勾选仓库都按账户隔离；
 *  - 自动复制、清理间隔、调试开关属于全局设置。
 *
 * 安全提示：SharedPreferences 非加密存储，root/备份可读。
 */
class CredentialStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var cache: MutableList<Account>? = null

    // ---------- 账户列表 ----------

    private fun accounts(): MutableList<Account> {
        cache?.let { return it }
        val list = readAccounts()
        if (list.isEmpty()) {
            // 旧版本单账户数据迁移为“账户 1”。
            val legacyApp = prefs.getString(KEY_APP_ID, "") ?: ""
            val legacyInst = prefs.getString(KEY_INSTALLATION_ID, "") ?: ""
            val legacyKey = prefs.getString(KEY_PRIVATE_KEY, "") ?: ""
            val acc = Account("acc1", "账户 1", legacyApp, legacyInst, legacyKey)
            acc.permissions.putAll(readMap(KEY_PERMISSIONS))
            acc.grantedPermissions.putAll(readMap(KEY_GRANTED))
            list.add(acc)
            writeAccounts(list)
            prefs.edit().putString(KEY_CURRENT, "acc1").apply()
        }
        cache = list
        return list
    }

    fun accountList(): List<Account> = accounts().toList()

    var currentAccountId: String
        get() {
            val list = accounts()
            val id = prefs.getString(KEY_CURRENT, "") ?: ""
            if (list.any { it.id == id }) return id
            val first = list.first().id
            prefs.edit().putString(KEY_CURRENT, first).apply()
            return first
        }
        set(v) {
            prefs.edit().putString(KEY_CURRENT, v).apply()
        }

    fun current(): Account {
        val id = currentAccountId
        return accounts().first { it.id == id }
    }

    fun addAccount(label: String): Account {
        val id = "acc" + System.currentTimeMillis()
        val acc = Account(id, label.ifBlank { "新账户" }, "", "", "")
        val list = accounts()
        list.add(acc)
        writeAccounts(list)
        currentAccountId = id
        return acc
    }

    fun removeAccount(id: String): Boolean {
        val list = accounts()
        if (list.size <= 1) return false
        list.removeAll { it.id == id }
        writeAccounts(list)
        if (currentAccountId == id) currentAccountId = list.first().id
        return true
    }

    fun renameAccount(id: String, label: String) {
        val acc = accounts().firstOrNull { it.id == id } ?: return
        acc.label = label.ifBlank { acc.label }
        writeAccounts(accounts())
    }

    private fun touch() = writeAccounts(accounts())

    // ---------- 当前账户凭据 ----------

    var appId: String
        get() = current().appId
        set(v) { current().appId = v.trim(); touch() }

    var installationId: String
        get() = current().installationId
        set(v) { current().installationId = v.trim(); touch() }

    var privateKeyPem: String
        get() = current().privateKeyPem
        set(v) { current().privateKeyPem = v; touch() }

    /** 用户为每个权限选择的值：perm -> "none"/"read"/"write"。 */
    var permissions: Map<String, String>
        get() = current().permissions
        set(v) {
            val acc = current()
            acc.permissions.clear()
            acc.permissions.putAll(v)
            touch()
        }

    /** 探测得到的“安装已开放权限”表：perm -> "read"/"write"。 */
    var grantedPermissions: Map<String, String>
        get() = current().grantedPermissions
        set(v) {
            val acc = current()
            acc.grantedPermissions.clear()
            acc.grantedPermissions.putAll(v)
            touch()
        }

    /** 该账户上次勾选的仓库（owner/repo 全名）。 */
    var lastRepos: List<String>
        get() = current().lastRepos
        set(v) {
            val acc = current()
            acc.lastRepos.clear()
            acc.lastRepos.addAll(v)
            touch()
        }

    fun save(appId: String, installationId: String, privateKeyPem: String) {
        val acc = current()
        acc.appId = appId.trim()
        acc.installationId = installationId.trim()
        acc.privateKeyPem = privateKeyPem
        if (acc.label.isBlank()) acc.label = "App " + acc.appId
        touch()
    }

    fun clear() {
        cache = null
        prefs.edit().clear().apply()
    }

    // ---------- 全局设置 ----------

    var autoCopyToken: Boolean
        get() = prefs.getBoolean(KEY_AUTO_COPY, true)
        set(v) = prefs.edit().putBoolean(KEY_AUTO_COPY, v).apply()

    var cleanupIntervalDays: Int
        get() = prefs.getInt(KEY_CLEANUP_DAYS, 1)
        set(v) = prefs.edit().putInt(KEY_CLEANUP_DAYS, v).apply()

    var debugEnabled: Boolean
        get() = prefs.getBoolean(KEY_DEBUG_ENABLED, false)
        set(v) = prefs.edit().putBoolean(KEY_DEBUG_ENABLED, v).apply()

    var debugRedact: Boolean
        get() = prefs.getBoolean(KEY_DEBUG_REDACT, true)
        set(v) = prefs.edit().putBoolean(KEY_DEBUG_REDACT, v).apply()

    // ---------- 序列化 ----------

    private fun readAccounts(): MutableList<Account> {
        val s = prefs.getString(KEY_ACCOUNTS, "") ?: ""
        val out = ArrayList<Account>()
        if (s.isBlank()) return out
        val arr = Json.parse(s) as? List<*> ?: return out
        for (item in arr) {
            val m = item as? Map<*, *> ?: continue
            val id = m["id"] as? String ?: continue
            val acc = Account(
                id,
                (m["label"] as? String) ?: "账户",
                (m["app_id"] as? String) ?: "",
                (m["installation_id"] as? String) ?: "",
                (m["private_key_pem"] as? String) ?: ""
            )
            (m["permissions"] as? Map<*, *>)?.let { putStringMap(acc.permissions, it) }
            (m["granted"] as? Map<*, *>)?.let { putStringMap(acc.grantedPermissions, it) }
            (m["last_repos"] as? List<*>)?.let { l ->
                for (x in l) if (x is String) acc.lastRepos.add(x)
            }
            out.add(acc)
        }
        return out
    }

    private fun writeAccounts(list: List<Account>) {
        val arr = ArrayList<Any?>()
        for (a in list) {
            val m = LinkedHashMap<String, Any?>()
            m["id"] = a.id
            m["label"] = a.label
            m["app_id"] = a.appId
            m["installation_id"] = a.installationId
            m["private_key_pem"] = a.privateKeyPem
            m["permissions"] = a.permissions
            m["granted"] = a.grantedPermissions
            m["last_repos"] = a.lastRepos
            arr.add(m)
        }
        prefs.edit().putString(KEY_ACCOUNTS, Json.dumps(arr)).apply()
    }

    private fun readMap(key: String): Map<String, String> {
        val s = prefs.getString(key, "") ?: ""
        val out = LinkedHashMap<String, String>()
        if (s.isBlank()) return out
        val root = Json.parse(s) as? Map<*, *> ?: return out
        putStringMap(out, root)
        return out
    }

    private fun putStringMap(dst: MutableMap<String, String>, src: Map<*, *>) {
        for ((k, v) in src) if (k is String && v is String) dst[k] = v
    }

    companion object {
        private const val PREFS_NAME = "token_broker_prefs"
        private const val KEY_ACCOUNTS = "accounts"
        private const val KEY_CURRENT = "current_account"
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
