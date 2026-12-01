package app.replayclips

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import kotlin.math.abs
import kotlin.math.roundToInt

internal class FloatingSave(context: Context, save: () -> Unit) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val layout = WindowManager.LayoutParams(
        (78 * density).roundToInt(), (48 * density).roundToInt(),
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SECURE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        x = (16 * density).roundToInt()
        y = (72 * density).roundToInt()
    }
    private val button = Button(context).apply {
        text = "Salvar"
        contentDescription = "Salvar clipe"
        isAllCaps = false
        setTextColor(0xFF17210A.toInt())
        background = GradientDrawable().apply {
            setColor(0xFFC9FF72.toInt())
            cornerRadius = 24 * density
        }
        setOnClickListener { save() }
    }

    @SuppressLint("ClickableViewAccessibility", "RtlHardcoded")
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

    fun close() {
        if (button.isAttachedToWindow) windows.removeViewImmediate(button)
    }
}
