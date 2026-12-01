package app.replayclips

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

internal class GravityRipple(
    context: Context,
    private val originX: Float?,
    private val originY: Float?,
    private val frame: Bitmap?,
    private val palette: Palette,
    private val golden: Boolean = false,
    private val onFinished: (GravityRipple) -> Unit
) : View(context) {
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val maskPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val mesh = FloatArray((MESH_X + 1) * (MESH_Y + 1) * 2)
    private val location = IntArray(2)
    private val maskColors = intArrayOf(0xEEFFFFFF.toInt(), 0xDDFFFFFF.toInt(), 0x70FFFFFF, 0x00FFFFFF)
    private val maskStops = floatArrayOf(0f, 0.60f, 0.86f, 1f)
    private val start = SystemClock.uptimeMillis()
    private var finished = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val progress = ((SystemClock.uptimeMillis() - start).toFloat() / DURATION_MS).coerceAtMost(1f)
        if (progress >= 1f || !ValueAnimator.areAnimatorsEnabled()) {
            if (!finished) {
                finished = true
                post { onFinished(this) }
            }
            return
        }

        getLocationOnScreen(location)
        val cx = originX?.let { (it - location[0]).coerceIn(0f, width.toFloat()) } ?: width / 2f
        val cy = originY?.let { (it - location[1]).coerceIn(0f, height.toFloat()) } ?: height / 2f
        val reach = hypot(maxOf(cx, width - cx), maxOf(cy, height - cy))
        val density = resources.displayMetrics.density
        val front = reach * (0.035f + 0.965f * (1f - (1f - progress) * (1f - progress)))
        val fade = (1f - progress) * (1f - progress)
        frame?.let { drawRefraction(canvas, it, cx, cy, front, fade, progress, density) }

        edgePaint.color = if (golden) 0xFFFFC72C.toInt() else palette.base.toInt()
        edgePaint.strokeWidth = 11f * density
        edgePaint.alpha = (112 * fade).toInt()
        canvas.drawCircle(cx, cy, front, edgePaint)

        edgePaint.color = if (golden) 0xFFFFF4A4.toInt() else palette.highlight.toInt()
        edgePaint.strokeWidth = 2.2f * density
        edgePaint.alpha = (152 * fade).toInt()
        canvas.drawCircle(cx, cy, front, edgePaint)
        edgePaint.color = if (golden) 0xFFFF9E19.toInt() else palette.accent.toInt()
        edgePaint.strokeWidth = 4f * density
        edgePaint.alpha = (92 * fade).toInt()
        canvas.drawCircle(cx, cy, front * 0.89f, edgePaint)
        postInvalidateOnAnimation()
    }

    private fun drawRefraction(canvas: Canvas, image: Bitmap, cx: Float, cy: Float, front: Float,
        fade: Float, progress: Float, density: Float) {
        val scale = maxOf(width.toFloat() / image.width, height.toFloat() / image.height)
        val imageWidth = image.width * scale
        val imageHeight = image.height * scale
        val left = (width - imageWidth) / 2f
        val top = (height - imageHeight) / 2f
        val wellWidth = 56f * density
        val waveWidth = 85f * density
        var i = 0
        for (row in 0..MESH_Y) {
            val y = top + row * imageHeight / MESH_Y
            for (column in 0..MESH_X) {
                val x = left + column * imageWidth / MESH_X
                val dx = x - cx
                val dy = y - cy
                val r = hypot(dx, dy)
                val relative = (r - front) / waveWidth
                val wave = sin(relative * PI.toFloat() * 1.35f) * exp(-relative * relative)
                val well = exp(-(r / wellWidth) * (r / wellWidth))
                val push = (32f * wave * fade - 34f * well * (1f - progress)) * density
                val twist = 0.33f * well * (1f - progress)
                val denominator = r.coerceAtLeast(2f)
                mesh[i++] = x + dx / denominator * push - dy * twist
                mesh[i++] = y + dy / denominator * push + dx * twist
            }
        }

        val size = (front + waveWidth).coerceAtLeast(1f)
        val layer = canvas.saveLayer((cx - size).coerceAtLeast(0f), (cy - size).coerceAtLeast(0f),
            (cx + size).coerceAtMost(width.toFloat()), (cy + size).coerceAtMost(height.toFloat()), null)
        imagePaint.alpha = (255 * (1f - progress * progress)).toInt()
        canvas.drawBitmapMesh(image, MESH_X, MESH_Y, mesh, 0, null, 0, imagePaint)
        maskPaint.shader = RadialGradient(cx, cy, size, maskColors, maskStops, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
        canvas.restoreToCount(layer)
    }

    companion object {
        private const val DURATION_MS = 860L
        private const val MESH_X = 40
        private const val MESH_Y = 26

        fun window() = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Combined with the feedback window, this remains below the default touch-opacity limit.
            alpha = 0.40f
        }
    }
}
