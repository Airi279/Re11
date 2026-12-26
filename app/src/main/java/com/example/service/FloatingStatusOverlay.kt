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
    private var statsTextView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private data class RowViewHolder(
        val root: LinearLayout,
        val dotView: View,
        val dotBg: GradientDrawable,
        val nameTv: TextView,
        val timeTv: TextView,
        var pulsing: Boolean = false,
        var pulseAnim: ObjectAnimator? = null
    )

    private var pulseAnimators = mutableListOf<ObjectAnimator>()
    private val rowHolders = mutableListOf<RowViewHolder>()
    private var lastRowPackages: List<String> = emptyList()
    private var disablePulseAnimations = false
    private var isShowing = false
    private var lastRowsSignature: String = ""
    private var lastStatsSignature: String = ""

    fun setDisablePulse(disabled: Boolean) {
        if (disablePulseAnimations == disabled) return
        disablePulseAnimations = disabled
        mainHandler.post {
            if (disabled) {
                clearPulseAnimators()
            }
            lastRowsSignature = ""
        }
    }

    private fun uiScale(): Float {
        val sw = context.resources.configuration.smallestScreenWidthDp
        val dpi = context.resources.displayMetrics.densityDpi
        return when {
            sw >= 600 && dpi <= 200 -> 1.55f
            sw >= 600 -> 1.38f
            dpi <= 180 -> 1.25f
            dpi <= 220 -> 1.12f
            else -> 1.0f
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value * uiScale(),
        context.resources.displayMetrics
    ).toInt()

    private fun sp(value: Float): Float = value * uiScale()

    fun canShow(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        mainHandler.post {
            if (isShowing || !canShow()) return@post

            // Outer transparent container stacking:
            //   1) Dedicated floating CPU/RAM% pill (ABOVE the Rejoin overlay)
            //   2) Rejoin floating status card
            val outerWrapper = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }

            // 1) Separate floating CPU/RAM% pill sitting above the Rejoin status overlay
            val statsPill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(4), dp(12), dp(4))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(Color.parseColor("#E6160D09"))
                    setStroke(dp(1), Color.parseColor("#C68B59"))
                }
                elevation = dp(10).toFloat()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
            }

            val statsTv = TextView(context).apply {
                text = "CPU --% • RAM --%"
                setTextColor(Color.parseColor("#D7C0AE"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(11.5f))
                typeface = Typeface.MONOSPACE
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            statsPill.addView(statsTv)
            outerWrapper.addView(statsPill)
            statsTextView = statsTv

            // 2) Main Rejoin floating status card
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
                minimumWidth = dp(268)
                layoutParams = LinearLayout.LayoutParams(
                    dp(268),
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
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
                setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(12.5f))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(9), dp(3), dp(9), dp(3))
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
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            val listLayout = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            scrollView.addView(listLayout)
            container.addView(scrollView)
            outerWrapper.addView(container)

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

            outerWrapper.setOnTouchListener { _, event ->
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
                        runCatching { windowManager.updateViewLayout(outerWrapper, params) }
                        true
                    }

                    else -> false
                }
            }

            runCatching {
                windowManager.addView(outerWrapper, params)
                rootView = outerWrapper
                rowsContainer = listLayout
                layoutParams = params
                isShowing = true
                lastRowsSignature = ""
                lastStatsSignature = ""
            }
        }
    }

    fun updateSystemStats(cpuPercent: Int?, ramPercent: Int?) {
        mainHandler.post {
            val tv = statsTextView ?: return@post
            if (!isShowing) return@post

            val text = when {
                cpuPercent != null && ramPercent != null -> "CPU $cpuPercent% • RAM $ramPercent%"
                ramPercent != null -> "CPU --% • RAM $ramPercent%"
                cpuPercent != null -> "CPU $cpuPercent% • RAM --%"
                else -> "CPU --% • RAM --%"
            }
            val peak = maxOf(cpuPercent ?: 0, ramPercent ?: 0)
            val colorHex = when {
                cpuPercent == null && ramPercent == null -> "#D7C0AE"
                peak >= 90 -> "#FB7185"
                peak >= 70 -> "#FACC15"
                else -> "#4ADE80"
            }
            val sig = "$text|$colorHex"
            if (sig == lastStatsSignature) return@post
            lastStatsSignature = sig
            tv.text = text
            tv.setTextColor(Color.parseColor(colorHex))
        }
    }

    fun updateRows(rows: List<OverlayAccountRow>) {
        mainHandler.post {
            val container = rowsContainer ?: return@post
            if (!isShowing) return@post

            val sig = rows.joinToString("|") { "${it.packageName}:${it.displayName}:${it.status}:${it.elapsedSec}" }
            if (sig == lastRowsSignature) return@post
            lastRowsSignature = sig

            val pkgOrder = rows.map { it.packageName }
            if (rows.isEmpty()) {
                if (lastRowPackages.isNotEmpty() || container.childCount == 0) {
                    clearPulseAnimators()
                    rowHolders.clear()
                    lastRowPackages = emptyList()
                    container.removeAllViews()
                    val emptyTv = TextView(context).apply {
                        text = "🟢 กำลังเตรียมตัวโคลน..."
                        setTextColor(Color.parseColor("#FFF8E7"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(11.5f))
                        setPadding(dp(2), dp(2), dp(2), dp(2))
                    }
                    container.addView(emptyTv)
                }
                return@post
            }

            if (pkgOrder != lastRowPackages || rowHolders.size != rows.size) {
                clearPulseAnimators()
                rowHolders.clear()
                container.removeAllViews()
                lastRowPackages = pkgOrder

                rows.forEachIndexed { index, _ ->
                    val rowLayout = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                        setPadding(dp(2), dp(2), dp(2), if (index < rows.lastIndex) dp(3) else 0)
                    }
                    val dotBg = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor("#4ADE80"))
                    }
                    val dotView = View(context).apply {
                        val size = dp(9)
                        layoutParams = LinearLayout.LayoutParams(size, size).apply {
                            marginEnd = dp(6)
                        }
                        background = dotBg
                    }
                    val nameTv = TextView(context).apply {
                        setTextColor(Color.parseColor("#FFF8E7"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(11.5f))
                        typeface = Typeface.MONOSPACE
                        maxLines = 1
                        isSingleLine = true
                        ellipsize = TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                        ).apply {
                            marginEnd = dp(8)
                        }
                    }
                    val timeTv = TextView(context).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(11.5f))
                        typeface = Typeface.MONOSPACE
                        maxLines = 1
                        isSingleLine = true
                        ellipsize = null
                        gravity = Gravity.END
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                    }
                    rowLayout.addView(dotView)
                    rowLayout.addView(nameTv)
                    rowLayout.addView(timeTv)
                    container.addView(rowLayout)
                    rowHolders.add(RowViewHolder(rowLayout, dotView, dotBg, nameTv, timeTv))
                }
            }

            rows.forEachIndexed { index, row ->
                val holder = rowHolders[index]
                val dotColorHex = when (row.status) {
                    CloneStatus.IN_GAME -> "#4ADE80"
                    CloneStatus.WAITING -> "#FACC15"
                    CloneStatus.NEED_VERIFY -> "#FB7185"
                    CloneStatus.DISCONNECTED -> "#FB7185"
                }
                val dotColor = Color.parseColor(dotColorHex)
                holder.dotBg.setColor(dotColor)

                val shouldPulse = !disablePulseAnimations &&
                    (row.status == CloneStatus.IN_GAME ||
                        row.status == CloneStatus.WAITING)
                if (shouldPulse && !holder.pulsing) {
                    val anim = ObjectAnimator.ofFloat(holder.dotView, "alpha", 1f, 0.3f).apply {
                        duration = 900L
                        repeatMode = ValueAnimator.REVERSE
                        repeatCount = ValueAnimator.INFINITE
                        start()
                    }
                    holder.pulseAnim = anim
                    holder.pulsing = true
                    pulseAnimators.add(anim)
                } else if (!shouldPulse && holder.pulsing) {
                    holder.pulseAnim?.let {
                        it.cancel()
                        pulseAnimators.remove(it)
                    }
                    holder.pulseAnim = null
                    holder.pulsing = false
                    holder.dotView.alpha = 1f
                }

                if (holder.nameTv.text.toString() != row.displayName) {
                    holder.nameTv.text = row.displayName
                }
                val statusText = when (row.status) {
                    CloneStatus.IN_GAME -> "${row.elapsedSec}s"
                    CloneStatus.WAITING -> "open ${row.elapsedSec}s"
                    CloneStatus.NEED_VERIFY -> "verify ${row.elapsedSec}s"
                    CloneStatus.DISCONNECTED -> "offline ${row.elapsedSec}s"
                }
                if (holder.timeTv.text.toString() != statusText) {
                    holder.timeTv.text = statusText
                }
                holder.timeTv.setTextColor(dotColor)
            }
            container.requestLayout()
            rootView?.requestLayout()
        }
    }

    private fun clearPulseAnimators() {
        pulseAnimators.forEach { it.cancel() }
        pulseAnimators.clear()
        rowHolders.forEach {
            it.pulseAnim = null
            it.pulsing = false
            it.dotView.alpha = 1f
        }
    }

    fun hide() {
        mainHandler.post {
            clearPulseAnimators()
            rowHolders.clear()
            lastRowPackages = emptyList()
            if (!isShowing) return@post
            runCatching {
                rootView?.let { windowManager.removeView(it) }
            }
            rootView = null
            rowsContainer = null
            statsTextView = null
            layoutParams = null
            lastRowsSignature = ""
            lastStatsSignature = ""
            isShowing = false
        }
    }
}
