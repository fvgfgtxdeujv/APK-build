package qeruiop.dsh.token

/**
 * 权限归类目录 + 中文按钮名。
 *
 * 说明（用户要求）：
 *  - 每个权限仍然是一个“按钮”（点一下展开 禁止/只读/允许读写）；
 *  - 但按钮要“归类”，按下面的分类分组显示；
 *  - 按钮名字用中文。
 */
object PermissionCatalog {

    data class Category(val title: String, val perms: List<String>)

    /** 分类顺序即界面显示顺序。覆盖 Presets.VALID_GITHUB_PERMS 的全部 17 个权限。 */
    val categories: List<Category> = listOf(
        Category("代码与仓库", listOf("contents", "administration", "metadata", "pages")),
        Category("Actions 与工作流", listOf("actions", "workflows", "secrets", "variables")),
        Category("议题与合并", listOf("issues", "pull_requests", "checks")),
        Category("发布与部署", listOf("deployments", "environments", "packages")),
        Category("组织与集成", listOf("members", "organization_administration", "repository_hooks"))
    )

    /** 每个权限的简短中文说明（GitHub 权限名 -> 中文）。显示为「英文权限名 + 中文」。 */
    private val names: Map<String, String> = mapOf(
        "contents" to "内容",
        "administration" to "管理",
        "metadata" to "元数据",
        "pages" to "页面",
        "actions" to "操作",
        "workflows" to "工作流",
        "secrets" to "机密",
        "variables" to "变量",
        "issues" to "议题",
        "pull_requests" to "拉取请求",
        "checks" to "检查",
        "deployments" to "部署",
        "environments" to "环境",
        "packages" to "软件包",
        "members" to "成员",
        "organization_administration" to "组织管理",
        "repository_hooks" to "Webhook",
        "statuses" to "状态",
        "codespaces" to "代码空间",
        "agent_tasks" to "任务",
        "discussions" to "讨论",
        "attestations" to "证明",
        "code_quality" to "代码质量",
        "merge_queues" to "合并队列",
        "agent_secrets" to "机密",
        "agent_variables" to "变量",
        "security_events" to "安全事件",
        "actions_variables" to "变量",
        "artifact_metadata" to "元数据",
        "codespaces_secrets" to "机密",
        "dependabot_secrets" to "机密",
        "codespaces_metadata" to "元数据",
        "repository_creation" to "创建仓库",
        "repository_projects" to "项目",
        "vulnerability_alerts" to "漏洞警报",
        "repository_advisories" to "安全公告",
        "copilot_agent_settings" to "Copilot 设置",
        "secret_scanning_alerts" to "机密扫描警报",
        "installation_repositories" to "安装仓库",
        "license_compliance_alerts" to "许可证合规警报",
        "repository_license_policy" to "许可证策略",
        "codespaces_lifecycle_admin" to "生命周期管理",
        "repository_custom_properties" to "自定义属性",
        "secret_scanning_bypass_requests" to "绕过请求",
        "repo_secret_scanning_dismissal_requests" to "忽略请求"
    )

    /** 内置分类覆盖的全部权限名。 */
    private val known: Set<String> = categories.flatMap { it.perms }.toSet()

    /**
     * 按“已授予权限”返回分类：
     * 内置 17 个按原分类显示；其余已授予但未内置的权限统一放进“其他权限”，
     * 避免 GitHub 上开了更多权限、App 里却完全不显示。
     */
    fun categoriesFor(granted: Map<String, String>): List<Category> {
        val extra = granted.keys.filter { it !in known }.sorted()
        return if (extra.isEmpty()) categories else categories + Category("其他权限", extra)
    }

    /**
     * 显示名：统一「英文权限名 + 中文」，如 `actions 操作`、`agent_secrets 机密`。
     * 没有中文说明的直接显示 GitHub 原始权限名。
     */
    fun name(perm: String): String {
        val cn = names[perm] ?: return perm
        return "$perm $cn"
    }
}
