package qeruiop.dsh.token

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 权限选择界面（主界面选完仓库、点“下一个”进入）。
 *
 * 用户要求：
 *  - 权限要“归类”（按 PermissionCatalog 的分类分组）；
 *  - 每个权限是一个按钮，点开才展开 禁止 / 只读 / 允许读写；
 *  - 按钮名字用中文；
 *  - 安装没开放的权限 → 按钮灰色、点不开；只开放只读 → “允许读写”灰色；
 *  - 选完后在本界面直接“生成 Token”。
 *
 * 探测结果来自设置界面（用户选的“设置界面探测并存下来”），此处只读取并展示。
 */
class PermissionActivity : Activity() {

    companion object {
        const val EXTRA_REPOS = "extra_repos"
    }

    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var store: CredentialStore
    private lateinit var tplStore: TemplateStore

    private lateinit var summaryText: TextView
    private lateinit var container: LinearLayout
    private lateinit var genBtn: Button
    private lateinit var tokenText: TextView
    private lateinit var copyBtn: Button

    private var repos: List<String> = emptyList()
    private var granted: Map<String, String> = emptyMap()
    private val selection = LinkedHashMap<String, String>()
    private val expanded = HashMap<String, Boolean>()
    private var lastToken: String? = null
    private var lastExpiresAt = ""
    private var lastReposText = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_permission)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        store = CredentialStore(this)
        tplStore = TemplateStore(this)
        repos = intent.getStringArrayListExtra(EXTRA_REPOS) ?: arrayListOf()
        granted = store.grantedPermissions

        summaryText = findViewById(R.id.text_perm_summary)
        container = findViewById(R.id.perm_container)
        genBtn = findViewById(R.id.btn_generate_token)
        tokenText = findViewById(R.id.text_perm_token)
        copyBtn = findViewById(R.id.btn_perm_copy)

        val repoLines = if (repos.isEmpty()) "（未选择仓库）" else repos.joinToString("\n") { "· $it" }
        summaryText.text = getString(R.string.perm_repo_selected) + "（" + repos.size + "）：\n" + repoLines

        // 初始化选择：沿用上次保存的选择；未出现的默认“禁止”。
        val saved = store.permissions
        for ((perm, level) in granted) {
            val sel = saved[perm] ?: "none"
            selection[perm] = if (level == "read" && sel == "write") "read" else sel
        }

        copyBtn.isEnabled = false
        copyBtn.setOnClickListener { copyToken() }
        genBtn.setOnClickListener { generateToken() }
        findViewById<Button>(R.id.btn_apply_template).setOnClickListener { showApplyTemplateDialog() }
        findViewById<Button>(R.id.btn_save_template).setOnClickListener { showSaveTemplateDialog() }

        if (granted.isEmpty()) {
            container.addView(TextView(this).apply {
                text = getString(R.string.perm_nogranted)
                setPadding(0, dp(8), 0, dp(8))
            })
            genBtn.isEnabled = false
        } else {
            buildPermissionUi()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    private fun buildPermissionUi() {
        container.removeAllViews()
        container.addView(Ui.hint(this, getString(R.string.perm_tap_hint)))
        for (cat in PermissionCatalog.categories) {
            container.addView(Ui.category(this, cat.title))
            val card = Ui.card(this)
            for (perm in cat.perms) card.addView(buildPermRow(perm))
            container.addView(card)
        }
    }

    private fun buildPermRow(perm: String): View {
        val g = granted[perm]
        val levels = listOf("none" to "禁止", "read" to "只读", "write" to "允许读写")

        fun levelText(l: String): String = when (l) {
            "read" -> "只读"
            "write" -> "允许读写"
            else -> "禁止"
        }

        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(this@PermissionActivity, 58)
            setPadding(Ui.dp(this@PermissionActivity, 2), Ui.dp(this@PermissionActivity, 6),
                Ui.dp(this@PermissionActivity, 2), Ui.dp(this@PermissionActivity, 6))
            isClickable = true
        }
        val meta = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val nameView = Ui.text(this, PermissionCatalog.name(perm), 14f, Ui.TEXT, true)
        val subView = Ui.text(this, "当前：" + levelText(selection[perm] ?: "none"), 11.5f, Ui.MUTED)
        subView.setPadding(0, Ui.dp(this, 2), 0, 0)
        meta.addView(nameView)
        meta.addView(subView)

        val chip = Ui.levelChip(
            this,
            if (g == null) "未开放" else levelText(selection[perm] ?: "none"),
            g != null && (selection[perm] ?: "none") != "none"
        )
        val arrow = Ui.text(this, if (expanded[perm] == true) "▾" else "▸", 14f, Ui.MUTED)
        val arrowLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        arrowLp.marginStart = Ui.dp(this, 6)
        header.addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(chip)
        header.addView(arrow, arrowLp)

        if (g == null) {
            header.isEnabled = false
            header.alpha = 0.45f
            row.addView(header)
            return row
        }

        val options = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = if (expanded[perm] == true) View.VISIBLE else View.GONE
            setPadding(0, 0, 0, Ui.dp(this@PermissionActivity, 8))
        }
        val buttons = ArrayList<Button>()

        fun refreshChip(cur: String) {
            chip.background = Ui.round(
                this, 9f,
                if (cur == "none") Ui.CARD else Ui.PRIMARY_SOFT,
                if (cur == "none") Ui.DIVIDER else Ui.PRIMARY, 1
            )
            chip.setTextColor(if (cur == "none") 0xFFA9B6A9.toInt() else Ui.PRIMARY)
            chip.text = levelText(cur)
        }

        fun refresh() {
            val cur = selection[perm] ?: "none"
            for ((idx, b) in buttons.withIndex()) {
                val on = levels[idx].first == cur
                b.background = resources.getDrawable(
                    if (on) R.drawable.bg_seg_on else R.drawable.bg_seg_off
                )
                b.setTextColor(if (on) Ui.PRIMARY else Ui.MUTED)
            }
            subView.text = "当前：" + levelText(cur)
            refreshChip(cur)
        }

        for ((lvl, lab) in levels) {
            val allowed = lvl != "write" || g == "write"
            val b = Ui.segButton(this, lab, (selection[perm] ?: "none") == lvl, allowed)
            b.setOnClickListener {
                selection[perm] = lvl
                store.permissions = selection
                refresh()
            }
            buttons.add(b)
            options.addView(b)
        }
        refresh()

        header.setOnClickListener {
            expanded[perm] = !(expanded[perm] ?: false)
            arrow.text = if (expanded[perm] == true) "▾" else "▸"
            options.visibility = if (expanded[perm] == true) View.VISIBLE else View.GONE
        }

        row.addView(header)
        row.addView(options)
        return row
    }

    private fun generateToken() {
        val appId = store.appId
        val installationId = store.installationId
        val pem = store.privateKeyPem
        if (appId.isBlank() || installationId.isBlank() || pem.isBlank()) {
            Toast.makeText(this, R.string.status_need_config, Toast.LENGTH_LONG).show()
            return
        }
        if (repos.isEmpty()) {
            Toast.makeText(this, R.string.error_no_repo_selected, Toast.LENGTH_SHORT).show()
            return
        }

        // GitHub 的 access_tokens 接口只接受 read / write / admin；
        // “禁止”(none) 不能发给接口，直接不放进请求（未列出 = 不授予）。
        val permissions = LinkedHashMap<String, String>()
        for ((perm, level) in selection) {
            if (granted.containsKey(perm) &&
                (level == "read" || level == "write" || level == "admin")
            ) {
                permissions[perm] = level
            }
        }
        if (permissions.isEmpty()) {
            Toast.makeText(this, R.string.perm_need_one, Toast.LENGTH_LONG).show()
            return
        }

        setBusy(true)
        io.execute {
            try {
                val result = GitHubApi.createInstallationToken(
                    appId, installationId, pem, repos, permissions
                )
                main.post {
                    if (isFinishing) return@post
                    setBusy(false)
                    lastToken = result.token
                    lastExpiresAt = result.expiresAt
                    lastReposText = repos.joinToString(", ")
                    tokenText.visibility = View.VISIBLE
                    renderToken()
                    copyBtn.isEnabled = true
                    main.removeCallbacks(tick)
                    main.postDelayed(tick, 60_000L)
                    // 记入令牌库（持久保存），供“令牌库”界面查看与手动销毁。
                    TokenStore.add(
                        this@PermissionActivity,
                        TokenRecord(
                            result.token,
                            result.expiresAt,
                            System.currentTimeMillis(),
                            repos.toList(),
                            permissions.toMap(),
                            store.currentAccountId
                        )
                    )
                    // 生成后自动复制到剪贴板（设置里可关闭）；失败则仅提示，Token 仍显示在界面。
                    if (store.autoCopyToken) {
                        val ok = tryAutoCopy(result.token)
                        Toast.makeText(
                            this,
                            if (ok) R.string.auto_copied else R.string.auto_copy_failed,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: Exception) {
                main.post {
                    if (isFinishing) return@post
                    setBusy(false)
                    tokenText.text = getString(R.string.status_error, describeError(e))
                }
            }
        }
    }

    private fun showApplyTemplateDialog() {
        val list = tplStore.list()
        if (list.isEmpty()) {
            Toast.makeText(this, R.string.template_none, Toast.LENGTH_SHORT).show()
            return
        }
        val names = list.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.template_apply)
            .setItems(names) { _, which -> applyTemplate(list[which]) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** 套用模板：把模板权限回填到当前选择，并按安装实际权限裁剪（只读不能被写成读写）。 */
    private fun applyTemplate(t: PermissionTemplate) {
        for (perm in granted.keys) {
            val g = granted[perm]
            val wanted = t.permissions[perm] ?: "none"
            val level = when {
                g == null -> "none"
                wanted == "write" && g != "write" -> "read"
                else -> wanted
            }
            selection[perm] = level
        }
        store.permissions = selection
        buildPermissionUi()
        Toast.makeText(this, R.string.template_applied, Toast.LENGTH_SHORT).show()
    }

    private fun showSaveTemplateDialog() {
        if (granted.isEmpty()) {
            Toast.makeText(this, R.string.template_need_perm, Toast.LENGTH_SHORT).show()
            return
        }
        val input = EditText(this).apply {
            hint = getString(R.string.template_name_hint)
            setSingleLine()
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@PermissionActivity, 20), 0, Ui.dp(this@PermissionActivity, 20), 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.template_save_current)
            .setView(wrap)
            .setPositiveButton(R.string.template_save) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, R.string.template_need_name, Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val perms = LinkedHashMap<String, String>()
                for ((k, v) in selection) if (v != "none") perms[k] = v
                if (perms.isEmpty()) {
                    Toast.makeText(this, R.string.template_need_perm, Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                tplStore.add(name, perms)
                Toast.makeText(this, R.string.template_saved, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun copyToken() {
        val t = lastToken ?: return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("token", t))
        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
    }

    /** 尝试自动复制；成功 true；异常 false（此时界面仍展示 Token，可手动点复制）。 */
    private fun tryAutoCopy(t: String): Boolean = try {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("token", t))
        true
    } catch (e: Exception) {
        false
    }

    private fun setBusy(busy: Boolean) {
        genBtn.isEnabled = !busy
        genBtn.text = getString(if (busy) R.string.status_generating else R.string.btn_generate_token)
    }

    private fun describeError(e: Exception): String = when (e) {
        is HttpStatusException -> "HTTP ${e.result.status}\n${e.result.body}"
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).toInt()

    private val tick = object : Runnable {
        override fun run() {
            renderToken()
            main.postDelayed(this, 60_000L)
        }
    }

    override fun onDestroy() {
        main.removeCallbacks(tick)
        super.onDestroy()
    }

    private fun renderToken() {
        val token = lastToken ?: return
        if (lastExpiresAt.isEmpty()) return
        val mins = remainingMinutes(lastExpiresAt)
        val base = getString(R.string.token_display).format(token, lastExpiresAt, lastReposText)
        val remain = if (mins <= 0) getString(R.string.token_expired)
        else getString(R.string.token_remaining, mins)
        tokenText.text = base + "\n" + remain
    }

    private fun remainingMinutes(expiresAt: String): Long {
        val probe = TokenRecord("", expiresAt, System.currentTimeMillis(), emptyList(), emptyMap(), "")
        val diff = TokenStore.expiryMillis(probe) - System.currentTimeMillis()
        return if (diff <= 0) 0 else (diff + 59_999) / 60_000
    }
}
