package qeruiop.dsh.token

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 令牌库界面（主界面右上角“令牌库”进入）。
 *
 * 用户要求：
 *  - 生成的 Token 自动存入并持久保存，在这里列出；
 *  - 支持手动销毁：调用 DELETE /installation/token（用令牌自身认证），成功返回 204；
 *  - 销毁前先做时间判断：若已超过 1 小时（令牌已过期），提示“已过期”并只从列表移除，不调接口；
 *  - 销毁成功后从列表移除该条记录。
 */
class TokenLibraryActivity : Activity() {

    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private lateinit var container: LinearLayout
    private lateinit var emptyText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_token_library)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        container = findViewById(R.id.token_container)
        emptyText = findViewById(R.id.text_token_empty)
        findViewById<Button>(R.id.btn_back).setOnClickListener { finish() }
        refresh()
        main.postDelayed(tick, 60_000L)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    private fun refresh() {
        val list = TokenStore.forAccount(this, CredentialStore(this).currentAccountId)
        container.removeAllViews()
        emptyText.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        val now = System.currentTimeMillis()
        for (record in list) container.addView(buildRow(record, now))
    }

    /** 令牌过期时刻：优先用 GitHub 返回的 expires_at，解析失败则用生成时间 + 1 小时。 */
    private fun expiryMillis(r: TokenRecord): Long = TokenStore.expiryMillis(r)

    private fun isExpired(r: TokenRecord, now: Long) = TokenStore.isExpired(r, now)

    private fun mask(token: String): String =
        if (token.length <= 18) token else token.substring(0, 12) + "…" + token.takeLast(6)

    private fun fmtTime(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(ms))

    private fun buildRow(r: TokenRecord, now: Long): View {
        val expired = isExpired(r, now)
        val card = Ui.card(this)

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tokenView = TextView(this).apply {
            text = mask(r.token)
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(Ui.TEXT)
            setTextIsSelectable(true)
        }
        val badge = TextView(this).apply {
            text = getString(
                if (expired) R.string.token_library_status_expired
                else R.string.token_library_status_valid
            )
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (expired) 0xFF8A7D63.toInt() else Ui.PRIMARY)
            background = resources.getDrawable(
                if (expired) R.drawable.bg_badge_expired else R.drawable.bg_badge_valid
            )
            setPadding(Ui.dp(this@TokenLibraryActivity, 9), Ui.dp(this@TokenLibraryActivity, 4),
                Ui.dp(this@TokenLibraryActivity, 9), Ui.dp(this@TokenLibraryActivity, 4))
        }
        top.addView(tokenView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(badge)

        val meta = TextView(this).apply {
            text = getString(R.string.token_library_expires, fmtTime(expiryMillis(r))) + "\n" +
                (if (expired) getString(R.string.token_expired)
                 else getString(R.string.token_remaining, remainingMinutes(r, now))) + "\n" +
                getString(
                    R.string.token_library_repos,
                    if (r.repositories.isEmpty()) "-" else r.repositories.joinToString(", ")
                )
            textSize = 12f
            setTextColor(Ui.MUTED)
            setPadding(0, Ui.dp(this@TokenLibraryActivity, 8), 0, 0)
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, Ui.dp(this@TokenLibraryActivity, 8), 0, 0)
        }
        val revokeBtn = Ui.danger(this, getString(if (expired) R.string.btn_remove else R.string.btn_revoke))
        revokeBtn.setOnClickListener { onRevoke(r, expired) }
        actions.addView(revokeBtn)

        card.addView(top)
        card.addView(meta)
        card.addView(actions)
        return card
    }

    private fun onRevoke(r: TokenRecord, expired: Boolean) {
        if (expired) {
            // 已超过 1 小时：令牌本就失效，无需调用接口，仅从列表移除。
            TokenStore.remove(this, r.token)
            Toast.makeText(this, R.string.revoke_expired_removed, Toast.LENGTH_LONG).show()
            refresh()
            return
        }
        io.execute {
            try {
                GitHubApi.revokeInstallationToken(r.token)
                main.post {
                    TokenStore.remove(this, r.token)
                    Toast.makeText(this, R.string.revoke_success, Toast.LENGTH_SHORT).show()
                    refresh()
                }
            } catch (e: Exception) {
                main.post {
                    Toast.makeText(
                        this,
                        getString(R.string.revoke_failed, describeError(e)),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun describeError(e: Exception): String {
        if (e is HttpStatusException) {
            val body = e.result.body
            return "HTTP ${e.result.status}" + if (body.isBlank()) "" else ": $body"
        }
        return e.message ?: e.javaClass.simpleName
    }

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            main.postDelayed(this, 60_000L)
        }
    }

    override fun onDestroy() {
        main.removeCallbacks(tick)
        super.onDestroy()
    }

    private fun remainingMinutes(r: TokenRecord, now: Long): Long {
        val diff = expiryMillis(r) - now
        return if (diff <= 0) 0 else (diff + 59_999) / 60_000
    }
}
