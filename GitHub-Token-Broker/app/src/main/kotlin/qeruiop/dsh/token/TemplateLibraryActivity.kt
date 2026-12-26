package qeruiop.dsh.token

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 模板库：列出所有权限模板，可新建 / 编辑 / 删除。模板数量不设上限。
 * 套用模板在“权限选择界面”里进行（回填后由用户确认再生成）。
 */
class TemplateLibraryActivity : Activity() {

    private lateinit var tStore: TemplateStore
    private lateinit var container: LinearLayout
    private lateinit var emptyText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_template_library)
        tStore = TemplateStore(this)
        container = findViewById(R.id.template_container)
        emptyText = findViewById(R.id.text_template_empty)

        findViewById<Button>(R.id.btn_template_back).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_template_new).setOnClickListener {
            startActivity(Intent(this, TemplateEditActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        container.removeAllViews()
        val list = tStore.list()
        if (list.isEmpty()) {
            emptyText.visibility = View.VISIBLE
            container.visibility = View.GONE
            return
        }
        emptyText.visibility = View.GONE
        container.visibility = View.VISIBLE

        for (t in list) {
            val card = Ui.card(this)

            val nameView = Ui.text(this, t.name, 16f, Ui.TEXT, true)
            card.addView(nameView)

            val summary = if (t.permissions.isEmpty()) {
                "未设置权限"
            } else {
                t.permissions.entries.joinToString("、") {
                    PermissionCatalog.name(it.key) + "=" + levelName(it.value)
                }
            }
            val sub = Ui.text(this, summary, 12f, Ui.MUTED)
            sub.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8))
            card.addView(sub)

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            val edit = Ui.ghost(this, getString(R.string.template_edit))
            edit.setOnClickListener {
                startActivity(
                    Intent(this, TemplateEditActivity::class.java)
                        .putExtra(TemplateEditActivity.EXTRA_ID, t.id)
                )
            }
            val del = Ui.danger(this, getString(R.string.template_delete))
            del.setOnClickListener { confirmDelete(t) }
            val lp1 = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp1.marginEnd = Ui.dp(this, 10)
            actions.addView(edit, lp1)
            actions.addView(del)
            card.addView(actions)

            container.addView(card)
        }
    }

    private fun confirmDelete(t: PermissionTemplate) {
        AlertDialog.Builder(this)
            .setTitle(R.string.template_delete_confirm_title)
            .setMessage(getString(R.string.template_delete_confirm_msg, t.name))
            .setPositiveButton(android.R.string.ok) { _, _ ->
                tStore.remove(t.id)
                render()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun levelName(v: String): String = when (v) {
        "read" -> "只读"
        "write" -> "允许读写"
        else -> "禁止"
    }
}
