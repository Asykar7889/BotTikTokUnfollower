package com.local.tiktokunfollower.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.local.tiktokunfollower.state.AutomationStatus
import kotlin.math.abs

class FloatingControlOverlay(
    private val context: Context,
    private val onTogglePause: () -> Unit,
    private val onStop: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var statusDot: View? = null
    private var counterText: TextView? = null
    private var pauseButton: TextView? = null

    fun show(status: AutomationStatus, count: Int, maxLimit: Int) {
        if (rootView != null) {
            update(status, count, maxLimit)
            return
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(96)
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(10), dp(8))
            elevation = dp(10).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#EB141720"))
                setStroke(dp(1), Color.parseColor("#2D3345"))
            }
        }

        val dot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#22C55E"))
            }
        }

        val counter = TextView(context).apply {
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(10)
            }
        }

        val pauseBtn = createPillButton(
            text = "Pause",
            bgColor = "#232838",
            textColor = "#25F4EE",
            marginEndDp = 6
        ) { onTogglePause() }

        val stopBtn = createPillButton(
            text = "✕",
            bgColor = "#33FE2C55",
            textColor = "#FE2C55",
            marginEndDp = 0
        ) { onStop() }

        container.addView(dot)
        container.addView(counter)
        container.addView(pauseBtn)
        container.addView(stopBtn)
        attachDragHandler(container, params)

        try {
            windowManager.addView(container, params)
            rootView = container
            layoutParams = params
            statusDot = dot
            counterText = counter
            pauseButton = pauseBtn
            update(status, count, maxLimit)
        } catch (_: Exception) {
            // Window may not be attachable during service teardown.
        }
    }

    fun update(status: AutomationStatus, count: Int, maxLimit: Int) {
        if (rootView == null) return
        val isPaused = status == AutomationStatus.PAUSED
        counterText?.text = "$count / $maxLimit"
        pauseButton?.text = if (isPaused) "Resume" else "Pause"
        (statusDot?.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (isPaused) "#F59E0B" else "#22C55E")
        )
    }

    fun hide() {
        val view = rootView ?: return
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
            // Already detached.
        } finally {
            rootView = null
            layoutParams = null
            statusDot = null
            counterText = null
            pauseButton = null
        }
    }

    private fun createPillButton(
        text: String,
        bgColor: String,
        textColor: String,
        marginEndDp: Int,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        this.text = text
        setTextColor(Color.parseColor(textColor))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setPadding(dp(10), dp(5), dp(10), dp(5))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(Color.parseColor(bgColor))
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            if (marginEndDp > 0) marginEnd = dp(marginEndDp)
        }
        setOnClickListener { onClick() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragHandler(view: View, params: WindowManager.LayoutParams) {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        params.x = initialX + dx
                        params.y = initialY + dy
                        try {
                            windowManager.updateViewLayout(view, params)
                        } catch (_: Exception) {
                            // Ignore if detached mid-drag.
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> isDragging
                else -> false
            }
        }
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
