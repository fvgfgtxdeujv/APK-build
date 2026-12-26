package qeruiop.dsh.token

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast

/**
 * 新建 / 编辑权限模板：名称 + 按分类勾选权限级别（禁止 / 只读 / 允许读写）。
 * 只允许选择“安装已开放”的权限；未开放的不显示可选项。
 */
class TemplateEditActivity : Activity() {

    companion object {
        const val EXTRA_ID = "extra_template_id"
    }

    private lateinit var credStore: CredentialStore
    private lateinit var tStore: TemplateStore
    private lateinit var nameEdit: EditText
    private lateinit var container: LinearLayout

    private var editingId: String? = null
    private var granted: Map<String, String> = emptyMap()
    private val selection = LinkedHashMap<String, String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_template_edit)

        credStore = CredentialStore(this)
        tStore = TemplateStore(this)
        granted = credStore.grantedPermissions

        nameEdit = findViewById(R.id.edit_template_name)
        container = findViewById(R.id.template_perm_container)

        editingId = intent.getStringExtra(EXTRA_ID)
        editingId?.let { id ->
            tStore.get(id)?.let { t ->
                nameEdit.setText(t.name)
                selection.putAll(t.permissions)
            }
        }

        findViewById<Button>(R.id.btn_template_cancel).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_template_save).setOnClickListener { saveTemplate() }

        if (granted.isEmpty()) {
            container.addView(Ui.hint(this, getString(R.string.perm_nogranted)))
        } else {
            buildRows()
        }
    }

    private fun buildRows() {
        container.removeAllViews()
        container.addView(Ui.hint(this, getString(R.string.template_edit_hint)))
        for (cat in PermissionCatalog.categories) {
            container.addView(Ui.category(this, cat.title))
            val card = Ui.card(this)
            var any = false
            for (perm in cat.perms) {
                val g = granted[perm] ?: continue
                any = true
                card.addView(buildPermRow(perm, g))
            }
            if (any) container.addView(card)
        }
    }

    private fun buildPermRow(perm: String, g: String): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(this@TemplateEditActivity, 52)
            setPadding(0, Ui.dp(this@TemplateEditActivity, 4), 0, Ui.dp(this@TemplateEditActivity, 4))
        }
        val nameView = Ui.text(this, PermissionCatalog.name(perm), 13.5f, Ui.TEXT, true)
        row.addView(nameView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val levels = listOf("none" to "禁止", "read" to "只读", "write" to "允许读写")
        val group = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val buttons = ArrayList<Button>()

        fun refresh() {
            val cur = selection[perm] ?: "none"
            for ((idx, b) in buttons.withIndex()) {
                val on = levels[idx].first == cur
                b.background = resources.getDrawable(if (on) R.drawable.bg_seg_on else R.drawable.bg_seg_off)
                b.setTextColor(if (on) Ui.PRIMARY else Ui.MUTED)
            }
        }

        for ((lvl, lab) in levels) {
            val allowed = lvl != "write" || g == "write"
            val b = Ui.segButton(this, lab, (selection[perm] ?: "none") == lvl, allowed)
            b.setOnClickListener {
                selection[perm] = lvl
                refresh()
            }
            buttons.add(b)
            group.addView(b)
        }
        refresh()

        row.addView(group, LinearLayout.LayoutParams(
            Ui.dp(this, 176), LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        return row
    }

    private fun saveTemplate() {
        val name = nameEdit.text.toString().trim()
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.template_need_name, Toast.LENGTH_SHORT).show()
            return
        }
        val perms = LinkedHashMap<String, String>()
        for ((k, v) in selection) if (v != "none") perms[k] = v
        if (perms.isEmpty()) {
            Toast.makeText(this, R.string.template_need_perm, Toast.LENGTH_SHORT).show()
            return
        }
        val id = editingId
        if (id == null) tStore.add(name, perms) else tStore.update(id, name, perms)
        Toast.makeText(this, R.string.template_saved, Toast.LENGTH_SHORT).show()
        finish()
    }
}
