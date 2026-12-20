package app.replayclips

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

internal class CaptureActionGlyph(private val photo: Boolean, color: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeWidth = 1.8f
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
    }
    private val detail = Path().apply {
        if (photo) {
            moveTo(7f, 7f)
            lineTo(9f, 4f)
            lineTo(15f, 4f)
            lineTo(17f, 7f)
        } else {
            moveTo(16f, 10f)
            lineTo(22f, 6f)
            lineTo(22f, 18f)
            lineTo(16f, 14f)
        }
    }

    override fun draw(canvas: Canvas) {
        val save = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
        canvas.drawRoundRect(2f, 7f, if (photo) 22f else 16f, 20f, 3f, 3f, paint)
        canvas.drawPath(detail, paint)
        if (photo) canvas.drawCircle(12f, 13f, 3.6f, paint)
        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
