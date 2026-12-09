package qeruiop.dsh.token

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 主界面：账户切换 + 仓库搜索/过滤 + 勾选具体仓库 → “下一个”进入权限选择。
 *
 * 规则（用户要求）：
 *  - 只能勾选具体仓库，至少勾选 1 个；没有“全选”，也不能一个都不选；
 *  - 顶部可下拉切换账户（多套 App 凭据）；
 *  - 仓库支持按名称搜索，并可按“仅私有 / 仅公开”过滤；
 *  - 每个账户各自记住上次勾选的仓库。
 */
class MainActivity : Activity() {

    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var store: CredentialStore

    private lateinit var statusText: TextView
    private lateinit var repoContainer: LinearLayout
    private lateinit var loadBtn: Button
    private lateinit var nextBtn: Button
    private lateinit var searchEdit: EditText
    private lateinit var filterSpinner: Spinner
    private lateinit var accountSpinner: Spinner

    private val repoChecks = ArrayList<CheckBox>()
    private var allRepos: List<GitHubApi.Repo> = emptyList()
    private var autoLoaded = false
    private var suppressAccount = false

    /** 仓库可见性过滤：0 全部，1 仅私有，2 仅公开。 */
    private var filterMode = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = CredentialStore(this)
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

        setupAccountBar()
        setupRepoFilters()
    }

    override fun onResume() {
        super.onResume()
        refreshAccountSpinner()
        refreshCredentialState()
        if (!autoLoaded && credsComplete()) {
            autoLoaded = true
            loadRepos()
        }
    }

    // ---------- 账户切换 ----------

    private fun setupAccountBar() {
        val settingsBtn = findViewById<Button>(R.id.btn_settings)
        val topRow = settingsBtn.parent as? LinearLayout ?: return
        accountSpinner = Spinner(this).apply {
            background = null
            minimumWidth = Ui.dp(this@MainActivity, 70)
        }
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.marginEnd = Ui.dp(this, 4)
        topRow.addView(accountSpinner, 0, lp)
        accountSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                if (suppressAccount) return
                val accounts = store.accountList()
                if (position !in accounts.indices) return
                val target = accounts[position]
                if (target.id == store.currentAccountId) return
                store.currentAccountId = target.id
                autoLoaded = false
                allRepos = emptyList()
                repoContainer.removeAllViews()
                repoChecks.clear()
                refreshCredentialState()
                if (credsComplete()) {
                    autoLoaded = true
                    loadRepos()
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun refreshAccountSpinner() {
        if (!::accountSpinner.isInitialized) return
        val accounts = store.accountList()
        val labels = accounts.map { it.label }
        suppressAccount = true
        accountSpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, labels
        ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        val idx = accounts.indexOfFirst { it.id == store.currentAccountId }
        if (idx >= 0) accountSpinner.setSelection(idx)
        suppressAccount = false
    }

    // ---------- 仓库搜索 / 过滤 ----------

    private fun setupRepoFilters() {
        val scroll = repoContainer.parent as? android.view.ViewGroup ?: return
        val page = scroll.parent as? LinearLayout ?: return
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 4))
        }
        searchEdit = EditText(this).apply {
            hint = "搜索仓库"
            setSingleLine()
            textSize = 14f
            setTextColor(Ui.TEXT)
            setHintTextColor(Ui.MUTED)
            background = resources.getDrawable(R.drawable.bg_input)
            setPadding(Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 8))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    renderRepos()
                }
            })
        }
        row.addView(searchEdit, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        filterSpinner = Spinner(this).apply {
            minimumWidth = Ui.dp(this@MainActivity, 96)
        }
        filterSpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, listOf("全部", "仅私有", "仅公开")
        ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        filterSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                filterMode = position
                renderRepos()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        val flp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        flp.marginStart = Ui.dp(this, 8)
        row.addView(filterSpinner, flp)

        // 插到 ScrollView 之前（属于同一个纵向 LinearLayout）。
        val idx = page.indexOfChild(scroll)
        page.addView(row, idx, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    // ---------- 基础状态 ----------

    private fun refreshCredentialState() {
        val ok = credsComplete()
        statusText.text = if (ok)
            getString(R.string.status_ready, MASK, MASK)
        else
            getString(R.string.status_need_config)
        loadBtn.isEnabled = ok
    }

    private fun credsComplete(): Boolean =
        store.appId.isNotBlank() && store.installationId.isNotBlank() && store.privateKeyPem.isNotBlank()

    private fun setBusy(busy: Boolean) {
        loadBtn.isEnabled = !busy && credsComplete()
        loadBtn.text = getString(if (busy) R.string.btn_loading else R.string.btn_load_repos)
    }

    private fun loadRepos() {
        if (!credsComplete()) {
            statusText.text = getString(R.string.status_need_config)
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
        allRepos = list
        renderRepos()
    }

    private fun renderRepos() {
        repoContainer.removeAllViews()
        repoChecks.clear()
        if (allRepos.isEmpty()) {
            statusText.text = getString(R.string.status_repos_empty)
            return
        }
        val q = if (::searchEdit.isInitialized) searchEdit.text.toString().trim().lowercase() else ""
        val filtered = allRepos.filter { r ->
            val okName = q.isEmpty() ||
                r.fullName.lowercase().contains(q) ||
                r.name.lowercase().contains(q)
            val okVis = when (filterMode) {
                1 -> r.private
                2 -> !r.private
                else -> true
            }
            okName && okVis
        }
        statusText.text = getString(R.string.status_repos_loaded, filtered.size)
        if (filtered.isEmpty()) {
            statusText.text = getString(R.string.status_no_matching_repo)
            return
        }
        val remembered = store.lastRepos.toHashSet()
        for ((index, repo) in filtered.withIndex()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = Ui.dp(this@MainActivity, 60)
                setPadding(0, Ui.dp(this@MainActivity, 6), 0, Ui.dp(this@MainActivity, 6))
                isClickable = true
            }
            val cb = CheckBox(this).apply {
                tag = repo.fullName
                isChecked = remembered.contains(repo.fullName)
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
            if (index < filtered.size - 1) repoContainer.addView(Ui.divider(this))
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
        // 记住该账户上次勾选的仓库。
        store.lastRepos = selected
        val intent = Intent(this, PermissionActivity::class.java)
        intent.putStringArrayListExtra(PermissionActivity.EXTRA_REPOS, selected)
        startActivity(intent)
    }

    private fun describeError(e: Exception): String = when (e) {
        is HttpStatusException -> "HTTP ${e.result.status}\n${e.result.body}"
        else -> e.message ?: e.toString()
    }

    companion object {
        private const val MASK = "xxx"
    }
}
