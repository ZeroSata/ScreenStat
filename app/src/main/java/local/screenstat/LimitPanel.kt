package local.screenstat

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.widget.*
import androidx.annotation.RequiresApi
import androidx.core.graphics.toColorInt
import java.time.ZoneId

// Only used while the restricted package is foreground. System navigation stays available.
@RequiresApi(35)
internal class LimitPanel(app: Context, private val limit: Limit) {
    private val context = app.createWindowContext(
        app.getSystemService(android.hardware.display.DisplayManager::class.java)
            .getDisplay(android.view.Display.DEFAULT_DISPLAY),
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    private val windows = context.getSystemService(WindowManager::class.java)
    private val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES
    private val ink = (if (dark) "#F0EFF8" else "#161726").toColorInt()
    private val surface = (if (dark) "#151622" else "#F5F5FF").toColorInt()
    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
    private val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(24), dp(28), dp(24), dp(28))
    }
    private val root = ScrollView(context).apply {
        isFillViewport = true
        setBackgroundColor(surface)
        isClickable = true
        addView(content)
    }
    private fun label(message: String, size: Float, bold: Boolean = false) = TextView(context).apply {
        text = message
        textSize = size
        gravity = Gravity.CENTER
        setTextColor(ink)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(9), 0, dp(9))
        content.addView(this)
    }
    private val remaining: TextView
    private var minutes = -1L
    init {
        val identity = app.appIdentity(limit.rule.pkg)
        content.addView(ImageView(context).apply { setImageBitmap(identity.icon) }, dp(72), dp(72))
        label(identity.name, 18f, true)
        label("Дневной лимит исчерпан", 26f, true)
        label("${durationLabel(limit.spend.used ?: limit.rule.budget)} из ${durationLabel(limit.rule.budget)}", 17f)
        remaining = label("", 15f)
        update()
        val help = label("ScreenStat · Резервный контроль", 14f)
        content.addView(Button(context).apply {
            text = "На главный экран"
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf("#5141AB".toColorInt())
            setOnClickListener {
                help.text = "Если переход недоступен, используйте системную кнопку или жест «Домой»."
                runCatching {
                    app.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }, -1, dp(60))
    }

    fun update() {
        val now = System.currentTimeMillis()
        val left = nextMidnight(now, ZoneId.systemDefault()) - now
        val rounded = (left + MINUTE - 1) / MINUTE
        if (minutes != rounded) {
            remaining.text = context.getString(R.string.limit_panel_until_midnight, durationLabel(rounded * MINUTE))
            minutes = rounded
        }
    }

    fun show(started: Long) {
        val params = WindowManager.LayoutParams(-1, -1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.OPAQUE)
        params.title = "ScreenStat · Лимиты"
        windows.addView(root, params)
        if (BuildConfig.DEBUG) root.postOnAnimation {
            android.util.Log.i("ScreenStatLimit", "backup frame delay (ms) = ${SystemClock.elapsedRealtime() - started}")
        }
    }

    fun close() {
        if (root.parent != null) windows.removeViewImmediate(root)
    }
}
