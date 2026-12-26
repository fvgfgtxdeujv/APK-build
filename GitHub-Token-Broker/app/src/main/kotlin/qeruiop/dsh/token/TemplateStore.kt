package qeruiop.dsh.token

import android.content.Context

/** 一个权限模板：只记录一组“权限 → 级别”。数量不设上限。 */
data class PermissionTemplate(
    val id: String,
    val name: String,
    val permissions: Map<String, String>
)

/**
 * 模板库持久化（SharedPreferences + JSON）。模板只存权限组合，不含仓库。
 */
class TemplateStore(context: Context) {

    private val prefs = context.getSharedPreferences("token_broker_templates", Context.MODE_PRIVATE)

    fun list(): List<PermissionTemplate> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return try {
            val arr = Json.parse(raw) as? List<*> ?: return emptyList()
            arr.mapNotNull { item ->
                val m = item as? Map<*, *> ?: return@mapNotNull null
                val id = m["id"] as? String ?: return@mapNotNull null
                val name = m["name"] as? String ?: ""
                val permsRaw = m["permissions"] as? Map<*, *> ?: emptyMap<Any?, Any?>()
                val perms = LinkedHashMap<String, String>()
                for (e in permsRaw.entries) {
                    val k = e.key as? String ?: continue
                    val v = e.value as? String ?: continue
                    perms[k] = v
                }
                PermissionTemplate(id, name, perms)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun get(id: String): PermissionTemplate? = list().firstOrNull { it.id == id }

    fun add(name: String, permissions: Map<String, String>): PermissionTemplate {
        val t = PermissionTemplate(java.util.UUID.randomUUID().toString(), name, LinkedHashMap(permissions))
        val all = list().toMutableList()
        all.add(t)
        persist(all)
        return t
    }

    fun update(id: String, name: String, permissions: Map<String, String>) {
        val all = list().toMutableList()
        val idx = all.indexOfFirst { it.id == id }
        if (idx >= 0) {
            all[idx] = PermissionTemplate(id, name, LinkedHashMap(permissions))
            persist(all)
        }
    }

    fun remove(id: String) {
        persist(list().filterNot { it.id == id })
    }

    private fun persist(all: List<PermissionTemplate>) {
        val arr = all.map {
            linkedMapOf<String, Any?>(
                "id" to it.id,
                "name" to it.name,
                "permissions" to it.permissions
            )
        }
        prefs.edit().putString(KEY, Json.dumps(arr)).apply()
    }

    companion object {
        private const val KEY = "templates"
    }
}
