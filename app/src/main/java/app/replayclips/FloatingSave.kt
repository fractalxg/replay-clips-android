package app.replayclips

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal class FloatingSave(
    private val context: Context,
    palette: Palette,
    size: FloatingSize,
    save: () -> Unit
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).roundToInt()

    @SuppressLint("RtlHardcoded")
    private val layout = WindowManager.LayoutParams(
        dp(size.dp), dp(size.dp), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SECURE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        x = dp(16)
        y = dp(72)
    }
    private val button = BlackHole(context, palette).apply {
        contentDescription = "Salvar clipe"
        isFocusable = true
        setOnClickListener { save() }
    }
    private var feedback: TextView? = null
    private val reveal = Runnable { showSavedLabel() }

    fun updateAppearance(palette: Palette, size: FloatingSize) {
        button.updatePalette(palette)
        val pixels = dp(size.dp)
        if (button.isAttachedToWindow && layout.width != pixels) {
            val screen = context.resources.displayMetrics
            val offset = (layout.width - pixels) / 2
            layout.x = (layout.x + offset).coerceIn(0, (screen.widthPixels - pixels).coerceAtLeast(0))
            layout.y = (layout.y + offset).coerceIn(0, (screen.heightPixels - pixels).coerceAtLeast(0))
            layout.width = pixels
            layout.height = pixels
            windows.updateViewLayout(button, layout)
        }
    }

    fun startSaving() {
        button.removeCallbacks(reveal)
        clearFeedback()
        button.startSaving()
    }

    fun finishSaving(saved: Boolean) {
        if (!button.isAttachedToWindow) return
        button.finishSaving(saved)
        if (saved) button.postDelayed(reveal, if (ValueAnimator.areAnimatorsEnabled()) IMPLODE_MS else 0L)
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        val slop = ViewConfiguration.get(button.context).scaledTouchSlop
        var touchX = 0f
        var touchY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        button.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchX = event.rawX
                    touchY = event.rawY
                    startX = layout.x
                    startY = layout.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    dragging = dragging || abs(dx) > slop || abs(dy) > slop
                    if (dragging) {
                        val screen = view.resources.displayMetrics
                        layout.x = (startX + dx.roundToInt()).coerceIn(0, (screen.widthPixels - layout.width).coerceAtLeast(0))
                        layout.y = (startY + dy.roundToInt()).coerceIn(0, (screen.heightPixels - layout.height).coerceAtLeast(0))
                        windows.updateViewLayout(view, layout)
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragging) view.performClick()
            }
            true
        }
        windows.addView(button, layout)
    }

    private fun showSavedLabel() {
        if (!button.isAttachedToWindow) return
        clearFeedback()
        val width = dp(144)
        val height = dp(44)
        val labels = WindowManager.LayoutParams(width, height, layout.type,
            layout.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = layout.gravity
            // Keep the feedback window below Android's touch-obscuring opacity threshold.
            alpha = 0.75f
            x = (layout.x + (layout.width - width) / 2)
                .coerceIn(0, (context.resources.displayMetrics.widthPixels - width).coerceAtLeast(0))
            y = (layout.y + (layout.height - height) / 2)
                .coerceIn(0, (context.resources.displayMetrics.heightPixels - height).coerceAtLeast(0))
        }
        val label = TextView(context).apply {
            text = "CLIPE SALVO!"
            gravity = Gravity.CENTER
            textSize = 18f
            setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC))
            setTextColor(0xFFFFF6A6.toInt())
            setShadowLayer(dp(5).toFloat(), 0f, dp(1).toFloat(), 0xFFFFAB00.toInt())
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        if (runCatching { windows.addView(label, labels) }.isFailure) return
        feedback = label
        if (ValueAnimator.areAnimatorsEnabled()) {
            label.scaleX = 0.65f
            label.scaleY = 0.65f
            label.animate().scaleX(1.22f).scaleY(1.22f).setDuration(130)
                .withEndAction {
                    if (feedback === label) {
                        label.animate().scaleX(1f).scaleY(1f)
                            .setDuration(150).withEndAction {
                                if (feedback === label) {
                                    label.animate().alpha(0f).translationY(-dp(6).toFloat()).setStartDelay(290)
                                        .setDuration(260).withEndAction { if (feedback === label) clearFeedback() }.start()
                                }
                            }.start()
                    }
                }.start()
        } else {
            label.postDelayed({ if (feedback === label) clearFeedback() }, 950)
        }
    }

    private fun clearFeedback() {
        val label = feedback ?: return
        feedback = null
        label.animate().cancel()
        if (label.isAttachedToWindow) windows.removeViewImmediate(label)
    }

    fun close() {
        button.removeCallbacks(reveal)
        clearFeedback()
        if (button.isAttachedToWindow) windows.removeViewImmediate(button)
    }

    internal class BlackHole(context: Context, initialPalette: Palette) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val orbit = RectF()
        private var palette = initialPalette
        private var glow = makeGlow(initialPalette)

        private fun makeGlow(palette: Palette) = RadialGradient(0f, 0f, 24f,
            intArrayOf(Color.TRANSPARENT, palette.base.toInt(), Color.TRANSPARENT),
            floatArrayOf(0.24f, 0.58f, 1f), Shader.TileMode.CLAMP)

        fun updatePalette(next: Palette) {
            if (palette == next) return
            palette = next
            glow = makeGlow(next)
            invalidate()
        }
        private var angle = 0f
        private var lastFrame = SystemClock.uptimeMillis()
        private var savingSince: Long? = null
        private var savedAt: Long? = null

        fun updateAppearance(palette: Palette, size: FloatingSize) {
        button.updatePalette(palette)
        val pixels = dp(size.dp)
        if (button.isAttachedToWindow && layout.width != pixels) {
            val screen = context.resources.displayMetrics
            val offset = (layout.width - pixels) / 2
            layout.x = (layout.x + offset).coerceIn(0, (screen.widthPixels - pixels).coerceAtLeast(0))
            layout.y = (layout.y + offset).coerceIn(0, (screen.heightPixels - pixels).coerceAtLeast(0))
            layout.width = pixels
            layout.height = pixels
            windows.updateViewLayout(button, layout)
        }
    }

    fun startSaving() {
            savedAt = null
            savingSince = SystemClock.uptimeMillis()
            invalidate()
        }

        fun finishSaving(saved: Boolean) {
            savingSince = null
            savedAt = if (saved) SystemClock.uptimeMillis() else null
            invalidate()
            if (saved && !ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(FEEDBACK_MS)
        }

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.className = "android.widget.Button"
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val animated = ValueAnimator.areAnimatorsEnabled()
            val now = SystemClock.uptimeMillis()
            val savingAge = savingSince?.let { now - it }
            val successAge = savedAt?.let { now - it }?.takeIf { it < FEEDBACK_MS }
            val delta = (now - lastFrame).coerceIn(0L, 50L)
            lastFrame = now
            if (animated) {
                val speed = when {
                    successAge != null -> 0.65f
                    savingAge != null -> 0.49f
                    else -> 0.08f
                }
                angle = (angle + delta * speed) % 360f
            }
            if (animated && isShown) postInvalidateOnAnimation()
            if (successAge != null && (!animated || successAge >= IMPLODE_MS)) return

            val scale = when {
                !animated -> 1f
                successAge != null -> {
                    val remaining = 1f - successAge.toFloat() / IMPLODE_MS
                    1.14f * remaining * remaining
                }
                savingAge != null && savingAge < 100 -> 1f + 0.23f * savingAge / 100f
                savingAge != null && savingAge < 240 -> 1.23f - 0.13f * (savingAge - 100) / 140f
                savingAge != null -> 1.10f
                else -> 1f
            }

            canvas.save()
            canvas.translate(width / 2f, height / 2f)
            val unit = minOf(width, height) / 60f * scale
            canvas.scale(unit, unit)
            paint.style = Paint.Style.FILL
            paint.shader = glow
            canvas.drawCircle(0f, 0f, 24f, paint)
            paint.shader = null

            canvas.save()
            canvas.rotate(27f + 5f * sin(angle * PI.toFloat() / 180f))
            orbit.set(-22f, -9f, 22f, 9f)
            val orbitAngle = if (animated) angle else 80f
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeWidth = 3f
            paint.color = palette.base.toInt()
            canvas.drawOval(orbit, paint)
            paint.color = palette.accent.toInt()
            canvas.drawArc(orbit, orbitAngle, 90f, false, paint)
            paint.color = palette.highlight.toInt()
            canvas.drawArc(orbit, orbitAngle + 160f, 62f, false, paint)
            paint.style = Paint.Style.FILL
            for (index in 0..2) {
                val position = orbitAngle * PI.toFloat() / 180f + index * 2.1f
                paint.color = if (index == 1) palette.accent.toInt() else palette.highlight.toInt()
                canvas.drawCircle(23f * cos(position), 11f * sin(position), 1.25f, paint)
            }
            canvas.restore()

            paint.color = 0xFF090414.toInt()
            canvas.drawCircle(0f, 0f, 10f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = palette.accent.toInt()
            orbit.set(-10.4f, -10.4f, 10.4f, 10.4f)
            canvas.drawArc(orbit, orbitAngle - 100f, 145f, false, paint)
            canvas.restore()
        }
    }

    private companion object {
        const val IMPLODE_MS = 180L
        const val FEEDBACK_MS = 1030L
    }
}
