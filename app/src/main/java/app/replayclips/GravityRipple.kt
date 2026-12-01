package app.replayclips

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.hypot
import kotlin.math.pow

internal class GravityRipple(
    context: Context,
    private val originX: Float,
    private val originY: Float,
    private val palette: Palette,
    private val onFinished: () -> Unit
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val location = IntArray(2)
    private val start = SystemClock.uptimeMillis()
    private var finished = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val elapsed = SystemClock.uptimeMillis() - start
        if (elapsed >= DURATION_MS || !ValueAnimator.areAnimatorsEnabled()) {
            if (!finished) {
                finished = true
                post { onFinished() }
            }
            return
        }

        getLocationOnScreen(location)
        val centerX = (originX - location[0]).coerceIn(0f, width.toFloat())
        val centerY = (originY - location[1]).coerceIn(0f, height.toFloat())
        val reach = hypot(maxOf(centerX, width - centerX), maxOf(centerY, height - centerY))
        val density = resources.displayMetrics.density
        for (index in 0..2) {
            val time = (elapsed - index * 80L).toFloat() / 610f
            if (time !in 0f..1f) continue
            val radius = reach * (1f - (1f - time).pow(1.35f))
            val strength = (1f - time).pow(1.6f)
            paint.color = palette.base.toInt()
            paint.alpha = (strength * 115).toInt()
            paint.strokeWidth = (9f - 4f * time) * density
            canvas.drawCircle(centerX, centerY, radius, paint)

            paint.color = palette.highlight.toInt()
            paint.alpha = (strength * 185).toInt()
            paint.strokeWidth = 1.7f * density
            canvas.drawCircle(centerX, centerY, radius + 1.5f * density, paint)

            paint.color = palette.accent.toInt()
            paint.alpha = (strength * 95).toInt()
            paint.strokeWidth = 1.1f * density
            if (radius > 4f * density) canvas.drawCircle(centerX, centerY, radius - 4f * density, paint)
        }
        postInvalidateOnAnimation()
    }

    companion object {
        private const val DURATION_MS = 790L

        fun window() = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Keep touches eligible for delivery to the app underneath the translucent window.
            alpha = 0.35f
        }
    }
}
