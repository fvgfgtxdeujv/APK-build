package qeruiop.dsh.token

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 统一的“清新自然（C）”视觉工具。
 * 仅用系统控件 + GradientDrawable 绘制，避免引入第三方库。
 */
object Ui {
    const val BG = 0xFFF3F7F2.toInt()
    const val CARD = 0xFFFFFFFF.toInt()
    const val TEXT = 0xFF1F2A22.toInt()
    const val MUTED = 0xFF56665A.toInt()
    const val DIVIDER = 0xFFDCE6DA.toInt()
    const val PRIMARY = 0xFF2F7D4F.toInt()
    const val PRIMARY_WEAK = 0xFFE4F0E7.toInt()
    const val PRIMARY_SOFT = 0xFFF0F7F1.toInt()
    const val ACCENT = 0xFFC9962A.toInt()
    const val DANGER = 0xFFB4453C.toInt()

    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density).toInt()

    fun round(c: Context, radiusDp: Float, fill: Int, stroke: Int? = null, strokeDp: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.shape = GradientDrawable.RECTANGLE
        g.cornerRadius = dp(c, radiusDp.toInt()).toFloat()
        g.setColor(fill)
        if (stroke != null && strokeDp > 0) g.setStroke(dp(c, strokeDp), stroke)
        return g
    }

    /** 白色卡片容器（圆角 + 细边 + 内边距 + 底部间距）。 */
    fun card(c: Context): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = round(c, 16f, CARD, 0xFFEAEFE8.toInt(), 1)
        setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14))
        elevation = dp(c, 2).toFloat()
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(c, 14) }
    }

    fun text(c: Context, s: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(c).apply {
            text = s
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    fun category(c: Context, s: String): TextView = TextView(c).apply {
        text = s
        textSize = 12.5f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(PRIMARY)
        letterSpacing = 0.05f
        setPadding(dp(c, 4), dp(c, 16), dp(c, 4), dp(c, 8))
    }

    fun hint(c: Context, s: String): TextView = TextView(c).apply {
        text = s
        textSize = 12f
        setTextColor(MUTED)
        setPadding(dp(c, 2), dp(c, 2), dp(c, 2), dp(c, 8))
    }

    fun levelChip(c: Context, s: String, set: Boolean): TextView = TextView(c).apply {
        text = s
        textSize = 12f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(if (set) PRIMARY else 0xFFA9B6A9.toInt())
        background = round(c, 9f, if (set) PRIMARY_SOFT else CARD, if (set) PRIMARY else DIVIDER, 1)
        setPadding(dp(c, 11), dp(c, 7), dp(c, 11), dp(c, 7))
    }

    fun segButton(c: Context, s: String, on: Boolean, enabled: Boolean): Button = Button(c).apply {
        text = s
        isAllCaps = false
        textSize = 12f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(if (on) PRIMARY else MUTED)
        background = round(c, 10f, if (on) PRIMARY_WEAK else CARD, if (on) PRIMARY else DIVIDER, 1)
        minHeight = dp(c, 40)
        minimumHeight = dp(c, 40)
        minWidth = 0
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.35f
        stateListAnimator = null
        setPadding(dp(c, 4), dp(c, 9), dp(c, 4), dp(c, 9))
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    fun primary(c: Context, s: String): Button = Button(c).apply {
        text = s
        isAllCaps = false
        textSize = 16f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.WHITE)
        background = round(c, 14f, PRIMARY)
        minHeight = dp(c, 52)
        minimumHeight = dp(c, 52)
        minWidth = 0
        stateListAnimator = null
        setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14))
    }

    fun ghost(c: Context, s: String): Button = Button(c).apply {
        text = s
        isAllCaps = false
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(TEXT)
        background = round(c, 13f, CARD, DIVIDER, 1)
        minHeight = dp(c, 42)
        minimumHeight = dp(c, 42)
        minWidth = 0
        stateListAnimator = null
        setPadding(dp(c, 12), dp(c, 9), dp(c, 12), dp(c, 9))
    }

    fun danger(c: Context, s: String): Button = Button(c).apply {
        text = s
        isAllCaps = false
        textSize = 12.5f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(DANGER)
        background = round(c, 10f, CARD, 0xFFE7C8C4.toInt(), 1)
        minHeight = dp(c, 38)
        minimumHeight = dp(c, 38)
        minWidth = 0
        stateListAnimator = null
        setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8))
    }

    fun divider(c: Context): android.view.View = android.view.View(c).apply {
        setBackgroundColor(DIVIDER)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 1)
        )
    }

    fun space(c: Context, h: Int): android.view.View = android.view.View(c).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(c, h))
    }
}
