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

    /**
     * 权限名的中文部分。显示时用「英文前缀（最后一段下划线之前）+ 中文」，
     * 例如 agent_tasks → agent任务、agent_secrets → agent机密、pull_requests → pull请求，
     * 避免出现 “agent_tasks任务” 这种中英重复。
     */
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
        "pull_requests" to "请求",
        "checks" to "检查",
        "deployments" to "部署",
        "environments" to "环境",
        "packages" to "包",
        "members" to "成员",
        "organization_administration" to "管理",
        "repository_hooks" to "钩子",
        "statuses" to "状态",
        "codespaces" to "代码空间",
        "agent_tasks" to "任务",
        "discussions" to "讨论",
        "attestations" to "证明",
        "code_quality" to "质量",
        "merge_queues" to "队列",
        "agent_secrets" to "机密",
        "agent_variables" to "变量",
        "security_events" to "事件",
        "actions_variables" to "变量",
        "artifact_metadata" to "元数据",
        "codespaces_secrets" to "机密",
        "dependabot_secrets" to "机密",
        "codespaces_metadata" to "元数据",
        "repository_creation" to "创建",
        "repository_projects" to "项目",
        "vulnerability_alerts" to "漏洞警报",
        "repository_advisories" to "安全公告",
        "copilot_agent_settings" to "设置",
        "secret_scanning_alerts" to "警报",
        "installation_repositories" to "仓库",
        "license_compliance_alerts" to "合规警报",
        "repository_license_policy" to "许可证策略",
        "codespaces_lifecycle_admin" to "生命周期",
        "repository_custom_properties" to "自定义属性",
        "secret_scanning_bypass_requests" to "绕过请求",
        "repo_secret_scanning_dismissal_requests" to "忽略请求"
    )

    /** 内置分类覆盖的全部权限名。 */
    private val known: Set<String> = categories.flatMap { it.perms }.toSet()

    fun categoriesFor(granted: Map<String, String>): List<Category> {
        val extra = granted.keys.filter { it !in known }.sorted()
        return if (extra.isEmpty()) categories else categories + Category("其他权限", extra)
    }

    /** 显示名：英文前缀 + 中文，例如 agent_tasks → agent任务。 */
    fun name(perm: String): String {
        val cn = names[perm] ?: return perm
        val head = perm.substringBeforeLast('_', perm)
        return head + cn
    }
}
