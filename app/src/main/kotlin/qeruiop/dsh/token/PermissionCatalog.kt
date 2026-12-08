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

    /** 每个权限的中文按钮名（GitHub 权限名 -> 中文）。 */
    private val names: Map<String, String> = mapOf(
        "contents" to "仓库内容",
        "administration" to "仓库管理",
        "metadata" to "元数据",
        "pages" to "Pages 页面",
        "actions" to "Actions",
        "workflows" to "工作流",
        "secrets" to "机密（Secrets）",
        "variables" to "变量（Variables）",
        "issues" to "议题（Issues）",
        "pull_requests" to "拉取请求（PR）",
        "checks" to "检查（Checks）",
        "deployments" to "部署",
        "environments" to "环境",
        "packages" to "软件包",
        "members" to "组织成员",
        "organization_administration" to "组织管理",
        "repository_hooks" to "Webhook"
    )

    fun name(perm: String): String = names[perm] ?: perm
}
