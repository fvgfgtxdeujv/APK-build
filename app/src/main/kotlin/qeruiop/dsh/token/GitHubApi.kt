package qeruiop.dsh.token

/**
 * GitHub App 相关 API 封装（对齐原 Python 脚本的行为，但去掉了 CLI 相关逻辑）：
 *  - 用 App 私钥生成 RS256 App JWT
 *  - 用 App JWT 换取 Installation Access Token
 *  - 用一次不限定仓库的 Installation Token 拉取该安装可访问的仓库列表
 *
 * 说明：仓库级 Token 通过 POST 体里的 "repositories": [repo_name, ...] 限定；
 * 不传 repositories 时 GitHub 会签发“该安装可访问的全部仓库”的 Token，
 * 本 App 主界面强制只能选具体仓库，因此生成 Token 时总会传具体仓库名。
 *
 * 权限（permissions）目前不在此实现：调用方传 null 即省略该字段，Token 默认带安装的全部权限。
 * 后续要加权限设置时，把 permissions 传进来即可（Presets 里已有预设表）。
 */
object GitHubApi {

    private const val API = "https://api.github.com"
    private const val UA = "qeruiop-dsh-token"
    private const val ACCEPT = "application/vnd.github+json"
    private const val API_VERSION = "2022-11-28"

    data class Repo(val id: Long, val fullName: String, val name: String, val private: Boolean)
    data class TokenResult(val token: String, val expiresAt: String)

    /** 用 App 凭据生成一个 App JWT。 */
    fun appJwt(appId: String, privateKeyPem: String): String = Jwt.generate(appId, privateKeyPem)

    private fun baseHeaders(jwt: String): MutableMap<String, String> = mutableMapOf(
        "Authorization" to "Bearer $jwt",
        "Accept" to ACCEPT,
        "X-GitHub-Api-Version" to API_VERSION,
        "User-Agent" to UA
    )

    private fun tokenHeaders(token: String): Map<String, String> = mapOf(
        "Authorization" to "Bearer $token",
        "Accept" to ACCEPT,
        "X-GitHub-Api-Version" to API_VERSION,
        "User-Agent" to UA
    )

    /**
     * 创建 Installation Access Token。
     * @param repositories 限定仓库名列表；null/空 表示不限定（全部仓库）
     * @param permissions  权限字典；null 表示省略（默认全部安装权限）
     */
    fun createInstallationToken(
        appId: String,
        installationId: String,
        privateKeyPem: String,
        repositories: List<String>?,
        permissions: Map<String, String>?
    ): TokenResult {
        val jwt = appJwt(appId, privateKeyPem)
        val bodyObj = linkedMapOf<String, Any?>()
        // GitHub 该接口的 repositories 只接受“仓库名”（如 APK-build），
        // 不接受 "owner/repo" 全名，否则会报 422：仓库不存在或不可访问。
        if (!repositories.isNullOrEmpty()) {
            bodyObj["repositories"] = repositories.map { it.substringAfterLast('/') }
        }
        if (!permissions.isNullOrEmpty()) bodyObj["permissions"] = permissions
        val body = Json.dumps(bodyObj)

        val url = "$API/app/installations/$installationId/access_tokens"
        val resp = Http.postJson(url, baseHeaders(jwt), body)
        if (resp.status !in 200..299) {
            // 对齐 Python 版本：422 且带了权限时，诊断“请求的权限是否超出安装实际授予范围”，
            // 并把差异明确回报给界面（而不是只抛一个干巴巴的 422）。
            if (resp.status == 422 && !permissions.isNullOrEmpty()) {
                val actual = try {
                    getInstallationPermissions(appId, installationId, privateKeyPem)
                } catch (e: Exception) {
                    null
                }
                if (actual != null) {
                    val (problems, usable) = diffPermissions(permissions, actual)
                    if (problems.isNotEmpty()) {
                        val detail = problems.joinToString("；") {
                            "${it.key} 请求=${it.requested} 实际=${it.actual}"
                        }
                        val tail = if (usable.isEmpty()) "（没有任何可用权限）"
                        else "（可用：${usable}）"
                        throw IllegalStateException("请求的权限超出安装实际授予范围：$detail$tail")
                    }
                }
            }
            throw HttpStatusException(resp)
        }
        return parseToken(resp.body)
    }

    private data class PermissionProblem(
        val key: String,
        val requested: String,
        val actual: String
    )

    private val PERM_RANK = mapOf("read" to 1, "write" to 2, "admin" to 3)

    /**
     * 对齐 Python diff_permissions：逐项比较“请求权限”和“安装实际权限”。
     *  - 实际中没有该项 → 问题，实际记为 <未授予>
     *  - 请求等级高于实际等级 → 问题
     *  - 否则进入 usable（可用交集）
     */
    private fun diffPermissions(
        requested: Map<String, String>,
        actual: Map<String, String>
    ): Pair<List<PermissionProblem>, LinkedHashMap<String, String>> {
        val problems = ArrayList<PermissionProblem>()
        val usable = LinkedHashMap<String, String>()
        for ((k, reqV) in requested) {
            val real = actual[k]
            if (real == null) {
                problems.add(PermissionProblem(k, reqV, "<未授予>"))
                continue
            }
            if ((PERM_RANK[reqV] ?: 0) > (PERM_RANK[real] ?: 0)) {
                problems.add(PermissionProblem(k, reqV, real))
                continue
            }
            usable[k] = reqV
        }
        return problems to usable
    }

    /**
     * 探测安装已授权的权限范围：GET /app/installations/{installation_id}
     * 返回安装对象里的 permissions（只含已开放的权限，值通常为 "read"/"write"）。
     * 未出现的权限名表示该安装根本没有开放该权限（界面据此把按钮置灰）。
     */
    fun getInstallationPermissions(
        appId: String,
        installationId: String,
        privateKeyPem: String
    ): Map<String, String> {
        val jwt = appJwt(appId, privateKeyPem)
        val url = "$API/app/installations/$installationId"
        val resp = Http.get(url, baseHeaders(jwt))
        if (resp.status !in 200..299) throw HttpStatusException(resp)
        val parsed = Json.parse(resp.body) as? Map<*, *>
            ?: throw IllegalStateException("响应不是 JSON 对象")
        val perms = parsed["permissions"] as? Map<*, *> ?: emptyMap<Any?, Any?>()
        val out = LinkedHashMap<String, String>()
        for (e in perms.entries) {
            val k = e.key as? String ?: continue
            val v = e.value as? String ?: continue
            out[k] = v
        }
        return out
    }

    /** 拉取该安装可访问的全部仓库（分页）。 */
    fun listRepositories(
        appId: String,
        installationId: String,
        privateKeyPem: String
    ): List<Repo> {
        // 先用不限定仓库的 Token 换取访问权限
        val installationToken = createInstallationToken(
            appId, installationId, privateKeyPem, repositories = null, permissions = null
        ).token

        val result = ArrayList<Repo>()
        var page = 1
        while (true) {
            val url = "$API/installation/repositories?per_page=100&page=$page"
            val resp = Http.get(url, tokenHeaders(installationToken))
            if (resp.status !in 200..299) throw HttpStatusException(resp)
            val parsed = Json.parse(resp.body)
            val root = parsed as? Map<*, *> ?: throw IllegalStateException("响应不是 JSON 对象")
            val total = (root["total_count"] as? Number)?.toInt() ?: 0
            val arr = root["repositories"] as? List<*> ?: emptyList<Any?>()
            for (item in arr) {
                val m = item as? Map<*, *> ?: continue
                val id = (m["id"] as? Number)?.toLong() ?: 0L
                val fullName = m["full_name"] as? String ?: continue
                val name = m["name"] as? String ?: fullName.substringAfterLast('/')
                val priv = m["private"] as? Boolean ?: false
                result.add(Repo(id, fullName, name, priv))
            }
            if (arr.size < 100 || result.size >= total) break
            page++
            if (page > 100) break // 安全上限
        }
        return result
    }

    private fun parseToken(body: String): TokenResult {
        val root = Json.parse(body) as? Map<*, *>
            ?: throw IllegalStateException("Token 响应不是 JSON 对象")
        val token = root["token"] as? String
            ?: throw IllegalStateException("响应缺少 token 字段")
        val expiresAt = root["expires_at"] as? String ?: ""
        return TokenResult(token, expiresAt)
    }

    /**
     * 用该 Installation Token 自身认证，撤销 / 销毁它。
     * DELETE /installation/token：成功返回 204 No Content，令牌立即失效。
     * 非 2xx 抛 HttpStatusException，由调用方提示。
     */
    fun revokeInstallationToken(token: String) {
        val resp = Http.delete("$API/installation/token", tokenHeaders(token))
        if (resp.status !in 200..299) throw HttpStatusException(resp)
    }
}
