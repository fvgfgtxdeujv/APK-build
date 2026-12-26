package qeruiop.dsh.token

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

/**
 * 设置界面：
 *  - 填写 GitHub App 凭据（app_id / installation_id / 私钥 PEM 可粘贴或选文件）
 *  - 点“保存并探测”后，用 App JWT 调 GET /app/installations/{id} 探测该安装已开放的权限范围，
 *    并把每个权限列成一个可展开按钮（禁止 / 只读 / 允许读写）：
 *      · 某权限安装根本没开 → 该按钮灰色、不可点；
 *      · 只开了只读 → “允许读写”选项灰色、不可点。
 */
class SettingsActivity : Activity() {

    private lateinit var store: CredentialStore
    private lateinit var appIdEdit: EditText
    private lateinit var installationIdEdit: EditText
    private lateinit var keyEdit: EditText
    private lateinit var probeBtn: Button
    private lateinit var probeStatus: TextView
    private lateinit var permissionContainer: LinearLayout
    private lateinit var autoCopySwitch: Switch
    private lateinit var debugEnabledSwitch: Switch
    private lateinit var debugRedactSwitch: Switch

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 探测到的“安装已授权权限”表：perm -> "read"/"write"；未出现 = 该权限完全没开。 */
    private var granted: Map<String, String> = emptyMap()

    /** 用户为每个权限选择的值：perm -> "none"/"read"/"write"。 */
    private val selection = LinkedHashMap<String, String>()

    /** 各权限列表的展开状态。 */
    private val expanded = HashMap<String, Boolean>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        store = CredentialStore(this)
        buildAccountCard()

        appIdEdit = findViewById(R.id.edit_app_id)
        installationIdEdit = findViewById(R.id.edit_installation_id)
        keyEdit = findViewById(R.id.edit_private_key)
        probeBtn = findViewById(R.id.btn_probe)
        probeStatus = findViewById(R.id.text_probe_status)
        permissionContainer = findViewById(R.id.permission_container)

        // 已保存的凭据不回显明文：显示“前 3 位 + xxx”作为已填写提示。
        // 保持该掩码原样保存 = 沿用已保存值；改成别的内容 = 覆盖。
        appIdEdit.setText(maskValue(store.appId))
        installationIdEdit.setText(maskValue(store.installationId))
        keyEdit.setText(maskValue(store.privateKeyPem))

        // 恢复上次的权限选择
        selection.putAll(store.permissions)

        findViewById<Button>(R.id.btn_pick_key).setOnClickListener { pickKeyFile() }
        findViewById<Button>(R.id.btn_save).setOnClickListener { saveAndFinish() }
        findViewById<Button>(R.id.btn_cancel).setOnClickListener { finish() }
        probeBtn.setOnClickListener { probePermissions() }
        findViewById<Button>(R.id.btn_view_debug_log).setOnClickListener {
            startActivity(Intent(this, DebugLogActivity::class.java))
        }

        autoCopySwitch = findViewById(R.id.switch_auto_copy)
        autoCopySwitch.isChecked = store.autoCopyToken
        autoCopySwitch.setOnCheckedChangeListener { _, checked -> store.autoCopyToken = checked }

        // 调试模式：记录令牌相关请求到文件；可切换是否脱敏
        debugEnabledSwitch = findViewById(R.id.switch_debug_enabled)
        debugRedactSwitch = findViewById(R.id.switch_debug_redact)
        debugEnabledSwitch.isChecked = store.debugEnabled
        debugRedactSwitch.isChecked = store.debugRedact
        debugEnabledSwitch.setOnCheckedChangeListener { _, checked ->
            store.debugEnabled = checked
            DebugLogger.update(store.debugEnabled, store.debugRedact)
        }
        debugRedactSwitch.setOnCheckedChangeListener { _, checked ->
            store.debugRedact = checked
            DebugLogger.update(store.debugEnabled, store.debugRedact)
        }
        findViewById<TextView>(R.id.text_debug_path).text =
            getString(R.string.settings_debug_path_hint, DebugLogger.logPath())

        // 令牌库自动清理间隔：关闭 / 每天 / 每周 / 每半个月 / 每月（对应天数值）
        val cleanupDays = intArrayOf(0, 1, 7, 15, 30)
        val cleanupSpinner = findViewById<Spinner>(R.id.spinner_cleanup)
        val options = resources.getStringArray(R.array.cleanup_interval_options)
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, options.toList())
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        cleanupSpinner.adapter = adapter
        val current = cleanupDays.indexOf(store.cleanupIntervalDays)
        cleanupSpinner.setSelection(if (current >= 0) current else 1)
        cleanupSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                store.cleanupIntervalDays = cleanupDays[position]
                CleanupScheduler.reschedule(this@SettingsActivity)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun pickKeyFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try {
            startActivityForResult(intent, REQ_PICK_KEY)
        } catch (e: Exception) {
            toast(getString(R.string.settings_no_file_picker))
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_KEY && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                val text = contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                } ?: return
                if (!text.contains("BEGIN") || !text.contains("PRIVATE KEY")) {
                    toast(getString(R.string.settings_not_pem))
                    return
                }
                keyEdit.setText(text.trim())
                toast(getString(R.string.settings_key_loaded))
            } catch (e: Exception) {
                toast(getString(R.string.settings_read_failed, e.message ?: ""))
            }
        }
    }

    /** 校验凭据输入，返回 (appId, installationId, pem) 或 null。 */
    private fun validatedCreds(): Triple<String, String, String>? {
        // 掩码原样或留空都表示沿用已保存值。
        val appText = appIdEdit.text.toString().trim()
        val instText = installationIdEdit.text.toString().trim()
        val keyText = keyEdit.text.toString().trim()
        val appId = if (appText.isEmpty() || appText == maskValue(store.appId)) store.appId else appText
        val installationId = if (instText.isEmpty() || instText == maskValue(store.installationId)) store.installationId else instText
        val pem = if (keyText.isEmpty() || keyText == maskValue(store.privateKeyPem)) store.privateKeyPem else keyText

        if (appId.isEmpty() || !appId.all { it.isDigit() }) {
            toast(getString(R.string.settings_invalid_app_id))
            return null
        }
        if (installationId.isEmpty() || !installationId.all { it.isDigit() }) {
            toast(getString(R.string.settings_invalid_installation_id))
            return null
        }
        if (pem.isEmpty() || !pem.contains("PRIVATE KEY")) {
            toast(getString(R.string.settings_invalid_key))
            return null
        }
        return Triple(appId, installationId, pem)
    }

    /** 保存凭据并探测一次安装已授权的权限范围，然后列出权限按钮。 */
    private fun probePermissions() {
        val creds = validatedCreds() ?: return
        val (appId, installationId, pem) = creds
        store.save(appId, installationId, pem)

        setProbing(true)
        executor.execute {
            try {
                val result = GitHubApi.getInstallationPermissions(appId, installationId, pem)
                mainHandler.post {
                    if (isFinishing) return@post
                    granted = result
                    clampSelection()
                    store.permissions = selection
                    // 把探测结果存下来，供“权限选择界面”直接用（用户要求：设置界面探测并存下来）
                    store.grantedPermissions = result
                    setProbing(false)
                    renderPermissions()
                }
            } catch (e: Exception) {
                mainHandler.post {
                    if (isFinishing) return@post
                    setProbing(false)
                    probeStatus.text = getString(R.string.probe_failed, describeError(e))
                }
            }
        }
    }

    /** 只保留“已开放”权限的选择；未开放的不写入（也就不会传给 Token）。默认一律“禁止”。 */
    private fun clampSelection() {
        // 清掉已不再开放，或不在目录里的历史选择
        val stale = selection.keys.filter { !granted.containsKey(it) }
        for (k in stale) selection.remove(k)

        for (perm in granted.keys) {
            val g = granted[perm] ?: continue
            val sel = selection[perm] ?: "none"
            val fixed = if (g == "read" && sel == "write") "read" else sel
            selection[perm] = fixed
        }
    }

    private fun setProbing(busy: Boolean) {
        probeBtn.isEnabled = !busy
        probeBtn.text = getString(if (busy) R.string.probe_running else R.string.btn_probe)
    }

    /** 探测结束后只显示状态；权限的具体选择放到“权限选择界面”（仓库选完点“下一个”进入）。 */
    private fun renderPermissions() {
        permissionContainer.removeAllViews()
        if (granted.isEmpty()) {
            probeStatus.text = getString(R.string.probe_none)
            return
        }
        probeStatus.text = getString(R.string.probe_ok_and_next, granted.size)
    }

    private fun buildPermissionRow(perm: String): View {
        val grantedLevel = granted[perm] // null = 未开放
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }

        val header = Button(this).apply {
            isAllCaps = false
            textSize = 15f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        if (grantedLevel == null) {
            // 该权限安装根本没开放：整个按钮灰色、不可点
            header.text = "$perm：${getString(R.string.perm_not_granted)}"
            header.isEnabled = false
            header.alpha = 0.35f
            row.addView(header)
            return row
        }

        val current = selection[perm] ?: "none"
        header.text = if (expanded[perm] == true) "$perm ▾" else "$perm ▸  ${levelLabel(current)}"
        header.setOnClickListener {
            expanded[perm] = !(expanded[perm] ?: false)
            renderPermissions()
        }
        row.addView(header)

        if (expanded[perm] == true) {
            val optRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(2), 0, dp(2))
            }
            for (level in LEVELS) {
                val enabled = when (level) {
                    "none", "read" -> true
                    "write" -> grantedLevel == "write"
                    else -> false
                }
                val optBtn = Button(this).apply {
                    isAllCaps = false
                    textSize = 14f
                    text = (if (current == level) "● " else "") + levelLabel(level)
                    isEnabled = enabled
                    alpha = if (enabled) 1f else 0.3f
                }
                optBtn.setOnClickListener {
                    selection[perm] = level
                    store.permissions = selection
                    renderPermissions()
                }
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                optRow.addView(optBtn, lp)
            }
            row.addView(optRow)
        }
        return row
    }

    private fun levelLabel(level: String): String = getString(
        when (level) {
            "read" -> R.string.perm_level_read
            "write" -> R.string.perm_level_write
            else -> R.string.perm_level_none
        }
    )

    private fun saveAndFinish() {
        val creds = validatedCreds() ?: return
        val (appId, installationId, pem) = creds
        store.save(appId, installationId, pem)
        store.permissions = selection
        toast(getString(R.string.settings_saved))
        finish()
    }

    private fun describeError(e: Exception): String = when (e) {
        is HttpStatusException -> "HTTP ${e.result.status}\n${e.result.body}"
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** 已保存值回显：前 3 位 + xxx（避免看起来像没填）。 */
    private fun maskValue(s: String): String = if (s.isBlank()) "" else s.take(3) + "xxx"

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val REQ_PICK_KEY = 1001
        private val LEVELS = listOf("none", "read", "write")
    }

    private fun buildAccountCard() {
        val content = findViewById<ViewGroup>(android.R.id.content)
        val root = content.getChildAt(0) as? LinearLayout ?: return
        val card = Ui.card(this)
        card.addView(Ui.text(this, "账户", 16f, Ui.TEXT, true))
        card.addView(Ui.text(this, "当前：" + store.current().label, 13f, Ui.MUTED))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(this@SettingsActivity, 8), 0, 0)
        }
        val addBtn = Ui.primary(this, "新建账户")
        addBtn.setOnClickListener { showAddAccountDialog() }
        val delBtn = Ui.danger(this, "删除当前")
        delBtn.setOnClickListener { confirmDeleteAccount() }
        row.addView(addBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lp.marginStart = Ui.dp(this, 8)
        row.addView(delBtn, lp)
        card.addView(row)
        root.addView(card, 1)
    }

    private fun showAddAccountDialog() {
        val input = EditText(this).apply {
            hint = "账户名称（可留空）"
            setSingleLine()
        }
        AlertDialog.Builder(this)
            .setTitle("新建账户")
            .setView(input)
            .setPositiveButton("创建") { _, _ ->
                store.addAccount(input.text.toString().trim())
                recreate()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun confirmDeleteAccount() {
        if (store.accountList().size <= 1) {
            Toast.makeText(this, "至少保留一个账户", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("删除当前账户")
            .setMessage("将删除当前账户及其权限选择、令牌记录，且不可恢复。确定删除？")
            .setPositiveButton("删除") { _, _ ->
                store.removeAccount(store.currentAccountId)
                recreate()
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
