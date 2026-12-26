package qeruiop.dsh.token

import android.content.Context

/**
 * 令牌库里的一条记录：生成成功时由权限界面写入，令牌库界面读取并支持手动销毁。
 *
 * @param token        完整的 Installation Token（销毁时必须用它自身去认证 DELETE /installation/token）
 * @param expiresAt    GitHub 返回的 expires_at（ISO-8601 字符串）
 * @param createdAt    生成时的本地时间（epoch millis），expiresAt 解析失败时用它 +1 小时兜底
 * @param repositories 该令牌限定的仓库 full_name 列表
 * @param permissions  该令牌请求的权限字典（perm -> none/read/write）
 */
data class TokenRecord(
    val token: String,
    val expiresAt: String,
    val createdAt: Long,
    val repositories: List<String>,
    val permissions: Map<String, String>,
    /** 归属账户 id；令牌库按当前账户隔离显示。 */
    val accountId: String = ""
)

/**
 * 令牌库持久化：以 JSON 数组形式存进应用私有 SharedPreferences（MODE_PRIVATE）。
 *
 * 注意：这里保存的是完整令牌明文（与既有凭据一致的存储方式），因为手动销毁时
 * 需要拿令牌本身去认证 DELETE /installation/token。令牌有效期约 1 小时。
 */
object TokenStore {
    private const val PREFS_NAME = "token_broker_prefs"
    private const val KEY_LIBRARY = "token_library"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): MutableList<TokenRecord> {
        val s = prefs(context).getString(KEY_LIBRARY, "") ?: ""
        if (s.isBlank()) return mutableListOf()
        val arr = runCatching { Json.parse(s) as? List<*> }.getOrNull() ?: return mutableListOf()
        val out = ArrayList<TokenRecord>()
        for (item in arr) {
            val m = item as? Map<*, *> ?: continue
            val token = m["token"] as? String ?: continue
            if (token.isBlank()) continue
            val expiresAt = m["expires_at"] as? String ?: ""
            val createdAt = (m["created_at"] as? Number)?.toLong() ?: 0L
            val repos = (m["repositories"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            val perms = LinkedHashMap<String, String>()
            (m["permissions"] as? Map<*, *>)?.forEach { (k, v) ->
                if (k is String && v is String) perms[k] = v
            }
            val accountId = m["account_id"] as? String ?: ""
            out.add(TokenRecord(token, expiresAt, createdAt, repos, perms, accountId))
        }
        return out
    }

    fun save(context: Context, list: List<TokenRecord>) {
        val arr = list.map { r ->
            linkedMapOf<String, Any?>(
                "token" to r.token,
                "expires_at" to r.expiresAt,
                "created_at" to r.createdAt,
                "repositories" to r.repositories,
                "permissions" to r.permissions,
                "account_id" to r.accountId
            )
        }
        prefs(context).edit().putString(KEY_LIBRARY, Json.dumps(arr)).apply()
    }

    /** 新增记录并持久化；同一 token 只保留一条，最新的排在最前。 */
    fun add(context: Context, record: TokenRecord) {
        val list = load(context)
        list.removeAll { it.token == record.token }
        list.add(0, record)
        save(context, list)
    }

    fun remove(context: Context, token: String) {
        val list = load(context)
        if (list.removeAll { it.token == token }) save(context, list)
    }

    /** 令牌过期时刻：优先用 GitHub 返回的 expires_at，解析失败则用生成时间 + 1 小时。 */
    fun expiryMillis(r: TokenRecord): Long {
        if (r.expiresAt.isNotBlank()) {
            try {
                return java.time.Instant.parse(r.expiresAt).toEpochMilli()
            } catch (_: Exception) {
                // 忽略，走兜底
            }
        }
        return r.createdAt + 3_600_000L
    }

    fun isExpired(r: TokenRecord, now: Long = System.currentTimeMillis()): Boolean =
        now >= expiryMillis(r)

    /**
     * 定期清理：删除所有已过期（超过 1 小时）的记录，保留仍有效的。
     * 返回被删除的条数。纯本地操作，不调用网络。
     */
    /** 只取某个账户的令牌，且把历史无归属的记录归到第一个账户。 */
    fun forAccount(context: Context, accountId: String): MutableList<TokenRecord> {
        val all = load(context)
        val hasLegacy = all.any { it.accountId.isBlank() }
        return all.filter {
            it.accountId == accountId || (it.accountId.isBlank() && hasLegacy && accountId == "acc1")
        }.toMutableList()
    }

    fun pruneExpired(context: Context): Int {
        val list = load(context)
        val now = System.currentTimeMillis()
        val before = list.size
        list.removeAll { isExpired(it, now) }
        val removed = before - list.size
        if (removed > 0) save(context, list)
        return removed
    }
}
