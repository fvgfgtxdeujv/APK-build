package qeruiop.dsh.token

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * 应用内查看调试日志。日志由 DebugLogger 写入
 * Android/data/<包名>/files/debug/token-flow.log。
 */
class DebugLogActivity : Activity() {

    private lateinit var logView: TextView
    private lateinit var emptyView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_debug_log)
        logView = findViewById(R.id.text_debug_log)
        emptyView = findViewById(R.id.text_debug_log_empty)
        findViewById<Button>(R.id.btn_debug_log_back).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_debug_log_refresh).setOnClickListener { render() }
        findViewById<Button>(R.id.btn_debug_log_copy).setOnClickListener { copyAll() }
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun currentFile(): File? {
        val p = DebugLogger.logPath()
        if (p.isBlank() || p.startsWith("(")) return null
        return File(p)
    }

    private fun render() {
        val f = currentFile()
        val text = try {
            if (f != null && f.exists() && f.length() > 0) f.readText() else ""
        } catch (e: Exception) {
            "读取日志失败：" + e.message
        }
        if (text.isBlank()) {
            logView.visibility = android.view.View.GONE
            emptyView.visibility = android.view.View.VISIBLE
            emptyView.text = getString(R.string.debug_log_empty)
        } else {
            emptyView.visibility = android.view.View.GONE
            logView.visibility = android.view.View.VISIBLE
            logView.text = text
        }
    }

    private fun copyAll() {
        val t = logView.text?.toString().orEmpty()
        if (t.isBlank()) {
            Toast.makeText(this, R.string.debug_log_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("debug-log", t))
        Toast.makeText(this, R.string.debug_log_copied, Toast.LENGTH_SHORT).show()
    }
}
