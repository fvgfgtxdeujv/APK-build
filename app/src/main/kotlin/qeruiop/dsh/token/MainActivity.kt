package qeruiop.dsh.token

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 主界面：选择具体仓库 → 点“下一个”进入权限选择界面。
 *
 * 规则（用户要求）：
 *  - 只能勾选具体仓库，至少勾选 1 个；
 *  - 没有“全选”，也不能一个都不选；
 *  - 不提供“全部仓库”全局 Token；
 *  - 仓库选好后，点右侧“下一个”进入权限选择界面。
 */
class MainActivity : Activity() {

    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var store: CredentialStore

    private lateinit var statusText: TextView
    private lateinit var repoContainer: LinearLayout
    private lateinit var loadBtn: Button
    private lateinit var nextBtn: Button

    /** 当前列表里的仓库勾选框，选中即勾选（每行左侧小方框）。 */
    private val repoChecks = ArrayList<CheckBox>()

    /** 进入界面时是否已自动拉取过仓库列表（避免每次 onResume 都重刷、清空已勾选）。 */
    private var autoLoaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = CredentialStore(this)
        // 确保后台清理任务存在（首次安装 / 重启后 / 设置变更后都会校正）。
        CleanupScheduler.reschedule(this)

        statusText = findViewById(R.id.text_status)
        repoContainer = findViewById(R.id.repo_container)
        loadBtn = findViewById(R.id.btn_load_repos)
        nextBtn = findViewById(R.id.btn_next)

        findViewById<Button>(R.id.btn_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<Button>(R.id.btn_token_library).setOnClickListener {
            startActivity(Intent(this, TokenLibraryActivity::class.java))
        }
        findViewById<Button>(R.id.btn_templates).setOnClickListener {
            startActivity(Intent(this, TemplateLibraryActivity::class.java))
        }
        loadBtn.setOnClickListener { loadRepos() }
        nextBtn.setOnClickListener { onNext() }
    }

    override fun onResume() {
        super.onResume()
        refreshCredentialState()
        // 进入界面即自动加载仓库列表（凭据齐全时）；只自动触发一次。
        if (!autoLoaded && credsComplete()) {
            autoLoaded = true
            loadRepos()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    private fun credsComplete(): Boolean =
        store.appId.isNotBlank() && store.installationId.isNotBlank() && store.privateKeyPem.isNotBlank()

    private fun refreshCredentialState() {
        val ok = credsComplete()
        statusText.text = if (ok)
            getString(R.string.status_ready, store.appId, store.installationId)
        else
            getString(R.string.status_need_config)
        loadBtn.isEnabled = ok
    }

    private fun setBusy(busy: Boolean) {
        loadBtn.isEnabled = !busy && credsComplete()
        loadBtn.text = getString(if (busy) R.string.status_loading else R.string.btn_load_repos)
    }

    private fun loadRepos() {
        if (!credsComplete()) {
            Toast.makeText(this, R.string.status_need_config, Toast.LENGTH_LONG).show()
            return
        }
        val appId = store.appId
        val installationId = store.installationId
        val pem = store.privateKeyPem

        setBusy(true)
        io.execute {
            try {
                val list = GitHubApi.listRepositories(appId, installationId, pem)
                main.post {
                    if (isFinishing) return@post
                    setBusy(false)
                    populateRepos(list)
                }
            } catch (e: Exception) {
                main.post {
                    if (isFinishing) return@post
                    setBusy(false)
                    statusText.text = getString(R.string.status_error, describeError(e))
                }
            }
        }
    }

    private fun populateRepos(list: List<GitHubApi.Repo>) {
        repoContainer.removeAllViews()
        repoChecks.clear()
        if (list.isEmpty()) {
            statusText.text = getString(R.string.status_repos_empty)
            return
        }
        statusText.text = getString(R.string.status_repos_loaded, list.size)
        val pad = (8 * resources.displayMetrics.density).toInt()
        for ((index, repo) in list.withIndex()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = Ui.dp(this@MainActivity, 60)
                setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 6))
                isClickable = true
            }
            val cb = CheckBox(this).apply {
                tag = repo.fullName
                setPadding(0, 0, Ui.dp(this@MainActivity, 12), 0)
            }
            val meta = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
            }
            meta.addView(Ui.text(this@MainActivity, repo.fullName, 15f, Ui.TEXT, true))
            meta.addView(Ui.text(this@MainActivity, if (repo.private) "私有仓库" else "公开仓库", 12f, Ui.MUTED))
            row.addView(cb)
            row.addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.setOnClickListener { cb.isChecked = !cb.isChecked }
            repoChecks.add(cb)
            repoContainer.addView(row)
            if (index < list.size - 1) repoContainer.addView(Ui.divider(this))
        }
    }

    private fun onNext() {
        val selected = ArrayList<String>()
        for (cb in repoChecks) {
            if (cb.isChecked) {
                val name = cb.tag as? String ?: continue
                selected.add(name)
            }
        }
        if (selected.isEmpty()) {
            Toast.makeText(this, R.string.error_no_repo_selected, Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(this, PermissionActivity::class.java)
        intent.putStringArrayListExtra(PermissionActivity.EXTRA_REPOS, selected)
        startActivity(intent)
    }

    private fun describeError(e: Exception): String = when (e) {
        is HttpStatusException -> "HTTP ${e.result.status}\n${e.result.body}"
        else -> e.message ?: e.javaClass.simpleName
    }
}
