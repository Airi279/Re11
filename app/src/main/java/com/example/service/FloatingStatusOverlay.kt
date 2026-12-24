package com.example.service

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.data.CloneStatus
import kotlin.math.abs

data class OverlayAccountRow(
    val packageName: String,
    val displayName: String,
    val status: CloneStatus,
    val elapsedSec: Long
)

/**
 * Compact draggable translucent dark chocolate floating status window showing ALL IDs:
 * -----------------------x
 * 🟢 Akjshdsksjh 35s
 * 🔴 jdhdhdjdhd offline 37s
 *
 * Pressing X closes the overlay, stops watchdog, and returns straight back to Ice Cream app.
 */
class FloatingStatusOverlay(
    private val context: Context,
    private val onCloseAndReturnToApp: () -> Unit
) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootView: LinearLayout? = null
    private var rowsContainer: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var pulseAnimators = mutableListOf<ObjectAnimator>()
    private var isShowing = false
    private var lastRowsSignature: String = ""

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        context.resources.displayMetrics
    ).toInt()

    fun canShow(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        mainHandler.post {
            if (isShowing || !canShow()) return@post

            val container = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(6), dp(10), dp(8))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(16).toFloat()
                    setColor(Color.parseColor("#E6160D09")) // Translucent dark chocolate
                    setStroke(dp(1), Color.parseColor("#C68B59")) // Caramel waffle border
                }
                elevation = dp(10).toFloat()
                minimumWidth = dp(220)
            }

            // Header bar: -----------------------x
            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(2), 0, 0, dp(4))
            }

            val dividerLine = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(2), 1f).apply {
                    marginEnd = dp(8)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(2).toFloat()
                    setColor(Color.parseColor("#88C68B59"))
                }
            }

            val closeBtn = TextView(context).apply {
                text = "✕"
                setTextColor(Color.parseColor("#FFF8E7"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(2), dp(8), dp(2))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor("#55FB7185"))
                }
                setOnClickListener {
                    onCloseAndReturnToApp()
                }
            }

            headerRow.addView(dividerLine)
            headerRow.addView(closeBtn)
            container.addView(headerRow)

            // Scrollable list of all account status rows
            val scrollView = ScrollView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            val listLayout = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                minimumWidth = dp(210)
            }
            scrollView.addView(listLayout)
            container.addView(scrollView)

            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                x = 0
                y = dp(18)
            }

            var initialX = 0
            var initialY = 0
            var initialTouchX = 0f
            var initialTouchY = 0f

            container.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (initialTouchY - event.rawY).toInt()
                        params.x = initialX + dx
                        params.y = (initialY + dy).coerceAtLeast(0)
                        runCatching { windowManager.updateViewLayout(container, params) }
                        true
                    }

                    else -> false
                }
            }

            runCatching {
                windowManager.addView(container, params)
                rootView = container
                rowsContainer = listLayout
                layoutParams = params
                isShowing = true
                lastRowsSignature = ""
            }
        }
    }

    fun updateRows(rows: List<OverlayAccountRow>) {
        mainHandler.post {
            val container = rowsContainer ?: return@post
            if (!isShowing) return@post

            val sig = rows.joinToString("|") { "${it.packageName}:${it.displayName}:${it.status}:${it.elapsedSec}" }
            if (sig == lastRowsSignature) return@post
            lastRowsSignature = sig

            clearPulseAnimators()
            container.removeAllViews()

            if (rows.isEmpty()) {
                val emptyTv = TextView(context).apply {
                    text = "🟢 กำลังเตรียมตัวโคลน..."
                    setTextColor(Color.parseColor("#FFF8E7"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setPadding(dp(2), dp(2), dp(2), dp(2))
                }
                container.addView(emptyTv)
                return@post
            }

            rows.forEachIndexed { index, row ->
                val rowLayout = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(2), dp(2), dp(2), if (index < rows.lastIndex) dp(3) else 0)
                }

                val dotColorHex = when (row.status) {
                    CloneStatus.IN_GAME -> "#4ADE80"      // Mint chip green
                    CloneStatus.WAITING -> "#FACC15"      // Vanilla yellow
                    CloneStatus.KEY_REQUIRED -> "#FACC15" // Vanilla yellow (awaiting executor key)
                    CloneStatus.NEED_VERIFY -> "#FB7185"  // Strawberry pink (verify/logout)
                    CloneStatus.DISCONNECTED -> "#FB7185" // Strawberry red-pink
                }
                val dotColor = Color.parseColor(dotColorHex)

                val dotView = View(context).apply {
                    val size = dp(9)
                    layoutParams = LinearLayout.LayoutParams(size, size).apply {
                        marginEnd = dp(6)
                    }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(dotColor)
                    }
                }

                // Gentle blinking pulse on green online / yellow waiting & key dots
                if (row.status == CloneStatus.IN_GAME ||
                    row.status == CloneStatus.WAITING ||
                    row.status == CloneStatus.KEY_REQUIRED
                ) {
                    val anim = ObjectAnimator.ofFloat(dotView, "alpha", 1f, 0.3f).apply {
                        duration = 900L
                        repeatMode = ValueAnimator.REVERSE
                        repeatCount = ValueAnimator.INFINITE
                        start()
                    }
                    pulseAnimators.add(anim)
                }

                val nameTv = TextView(context).apply {
                    text = row.displayName
                    setTextColor(Color.parseColor("#FFF8E7"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = Typeface.MONOSPACE
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    maxWidth = dp(130)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginEnd = dp(8)
                    }
                }

                val statusText = when (row.status) {
                    CloneStatus.IN_GAME -> "${row.elapsedSec}s"
                    CloneStatus.WAITING -> "open ${row.elapsedSec}s"
                    CloneStatus.KEY_REQUIRED -> "key ${row.elapsedSec}s"
                    CloneStatus.NEED_VERIFY -> "verify ${row.elapsedSec}s"
                    CloneStatus.DISCONNECTED -> "offline ${row.elapsedSec}s"
                }

                val timeTv = TextView(context).apply {
                    text = statusText
                    setTextColor(dotColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = Typeface.MONOSPACE
                    maxLines = 1
                }

                rowLayout.addView(dotView)
                rowLayout.addView(nameTv)
                rowLayout.addView(timeTv)
                container.addView(rowLayout)
            }
        }
    }

    private fun clearPulseAnimators() {
        pulseAnimators.forEach { it.cancel() }
        pulseAnimators.clear()
    }

    fun hide() {
        mainHandler.post {
            clearPulseAnimators()
            if (!isShowing) return@post
            runCatching {
                rootView?.let { windowManager.removeView(it) }
            }
            rootView = null
            rowsContainer = null
            layoutParams = null
            lastRowsSignature = ""
            isShowing = false
        }
    }
}
