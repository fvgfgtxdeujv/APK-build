package qeruiop.dsh.token

/**
 * 权限预设与合法权限名，完全对应原脚本。
 */
object Presets {

    // GitHub 官方合法的权限名清单（保持原脚本声明顺序，便于模糊匹配结果稳定）
    val VALID_GITHUB_PERMS: List<String> = listOf(
        "actions", "administration", "checks", "contents", "deployments",
        "environments", "issues", "metadata", "packages", "pages",
        "pull_requests", "repository_hooks", "secrets", "variables",
        "workflows", "members", "organization_administration"
    )

    private val P_CONTENTS_READ = mapOf("contents" to "read")
    private val P_CONTENTS_WRITE = mapOf("contents" to "write")
    private val P_ACTIONS_READ = mapOf("actions" to "read")
    private val P_ACTIONS_WRITE = mapOf("actions" to "write")
    private val P_WORKFLOWS_READ = mapOf("workflows" to "read")
    private val P_WORKFLOWS_WRITE = mapOf("workflows" to "write")

    val PERMISSION_PRESETS: LinkedHashMap<String, Map<String, String>> = linkedMapOf(
        "code-read" to P_CONTENTS_READ,
        "code-write" to P_CONTENTS_WRITE,
        "actions-read" to P_ACTIONS_READ,
        "actions-write" to P_ACTIONS_WRITE,
        "workflow-read" to P_WORKFLOWS_READ,
        "workflow-write" to P_WORKFLOWS_WRITE,
        "repo-ci-read" to (P_CONTENTS_READ + P_WORKFLOWS_READ),
        "repo-ci-write" to (P_CONTENTS_WRITE + P_WORKFLOWS_WRITE),
        "all" to linkedMapOf(
            "contents" to "write",
            "actions" to "write",
            "workflows" to "write"
        )
    )
}
