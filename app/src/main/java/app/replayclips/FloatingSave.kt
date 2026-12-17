package app.replayclips

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PointF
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
    sizeDp: Int,
    initialMovement: Boolean,
    private val save: (Boolean) -> Unit
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).roundToInt()

    @SuppressLint("RtlHardcoded")
    private val layout = WindowManager.LayoutParams(
        dp(sizeDp), dp(sizeDp), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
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
        setOnClickListener { chooseAction() }
    }
    private var feedback: TextView? = null
    private var menu: android.widget.LinearLayout? = null
    private var savedText = "CLIPE SALVO!"
    private var currentPalette = palette

    private fun chooseAction() {
        if (saving) return
        if (menu != null) {
            closeMenu()
            return
        }
        val options = CaptureOptions.read(context)
        if (!(options.clipsEnabled && options.printsEnabled)) {
            if (options.clipsEnabled || options.printsEnabled) save(options.printsEnabled)
            return
        }
        val column = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(actionPill("Tirar print", true), android.widget.LinearLayout.LayoutParams(-1, dp(48)))
            addView(actionPill("Salvar clipe", false), android.widget.LinearLayout.LayoutParams(-1, dp(48)).apply {
                topMargin = dp(6)
            })
        }
        val screen = button.resources.displayMetrics
        val width = dp(150).coerceAtMost(screen.widthPixels)
        val height = dp(102)
        val gap = dp(9)
        val centerX = layout.x + layout.width / 2
        val centerY = layout.y + layout.height / 2
        val openRight = screen.widthPixels - (layout.x + layout.width) >= layout.x
        val sideX = if (openRight) layout.x + layout.width + gap else layout.x - width - gap
        val horizontalSpace = maxOf(layout.x, screen.widthPixels - layout.x - layout.width)
        val params = WindowManager.LayoutParams(width, height, layout.type, layout.flags, PixelFormat.TRANSLUCENT).apply {
            gravity = layout.gravity
            if (horizontalSpace >= width + gap) {
                x = sideX
                y = (centerY - height / 2).coerceIn(0, (screen.heightPixels - height).coerceAtLeast(0))
            } else {
                x = (centerX - width / 2).coerceIn(0, (screen.widthPixels - width).coerceAtLeast(0))
                y = if (screen.heightPixels - layout.y - layout.height > layout.y) layout.y + layout.height + gap
                    else (layout.y - height - gap).coerceAtLeast(0)
                y = y.coerceIn(0, (screen.heightPixels - height).coerceAtLeast(0))
            }
        }
        if (runCatching { windows.addView(column, params) }.isSuccess) menu = column
    }

    private fun actionPill(title: String, print: Boolean): View {
        val accent = (if (print) currentPalette.highlight else currentPalette.accent).toInt()
        val ink = 0xFF10091E.toInt()
        val blend = androidx.core.graphics.ColorUtils::blendARGB
        val pill = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(blend(ink, accent, 0.38f), blend(ink, currentPalette.base.toInt(), 0.20f))
        ).apply {
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), accent)
        }
        return TextView(context).apply {
            text = title
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(10), 0)
            compoundDrawablePadding = dp(8)
            setCompoundDrawablesRelative(CaptureActionGlyph(print, accent).apply {
                setBounds(0, 0, dp(21), dp(21))
            }, null, null, null)
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(blend(0x00000000, accent, 0.35f)), pill, null)
            isFocusable = true
            setOnClickListener {
                closeMenu()
                save(print)
            }
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = "android.widget.Button"
                }
            }
        }
    }

    fun setPrintObscured(hidden: Boolean) {
        if (hidden) {
            closeMenu()
            clearGravityRipple()
            clearFeedback()
            button.removeCallbacks(reveal)
        }
        button.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    private fun closeMenu() {
        val view = menu ?: return
        menu = null
        runCatching { windows.removeViewImmediate(view) }
    }
    private var goldOnSave = false
    private var ripple: GravityRipple? = null
    private val reveal = Runnable { showSavedLabel() }
    private var moving = initialMovement
    private var windowAdded = false
    private var touching = false
    private var saving = false
    private var resumeAt = 0L
    private var motionX = 1
    private var motionY = 1
    private var carryX = 0f
    private var carryY = 0f
    private val motion = object : Runnable {
        override fun run() {
            if (!moving || !button.isAttachedToWindow) return
            if (!touching && !saving && menu == null && button.visibility == View.VISIBLE && SystemClock.uptimeMillis() >= resumeAt) {
                moveButton()
            }
            if (moving) button.postDelayed(this, 40L)
        }
    }

    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view: View) = updateMotion(moving)

        override fun onViewDetachedFromWindow(view: View) {
            view.removeCallbacks(motion)
        }
    }

    private fun moveButton() {
        val screen = button.resources.displayMetrics
        val maxX = (screen.widthPixels - layout.width).coerceAtLeast(0)
        val maxY = (screen.heightPixels - layout.height).coerceAtLeast(0)
        carryX += motionX * density * 1.12f
        carryY += motionY * density * 0.76f
        val stepX = carryX.toInt()
        val stepY = carryY.toInt()
        carryX -= stepX
        carryY -= stepY
        val nextX = (layout.x + stepX).coerceIn(0, maxX)
        val nextY = (layout.y + stepY).coerceIn(0, maxY)
        if (stepX != 0 && (nextX == 0 || nextX == maxX)) motionX = -motionX
        if (stepY != 0 && (nextY == 0 || nextY == maxY)) motionY = -motionY
        if (nextX == layout.x && nextY == layout.y) return
        layout.x = nextX
        layout.y = nextY
        if (runCatching { windows.updateViewLayout(button, layout) }.isFailure) moving = false
    }

    private fun updateMotion(enabled: Boolean) {
        moving = enabled
        button.removeCallbacks(motion)
        if (moving && button.isAttachedToWindow) button.postDelayed(motion, 40L)
    }

    fun updateAppearance(palette: Palette, sizeDp: Int, animateMovement: Boolean) {
        if (moving != animateMovement) updateMotion(animateMovement)
        currentPalette = palette
        button.updatePalette(palette)
        val pixels = dp(sizeDp)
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

    fun startSaving(showGoldenWave: Boolean = false) {
        saving = true
        goldOnSave = showGoldenWave
        button.removeCallbacks(reveal)
        clearFeedback()
        button.startSaving()
    }

    fun gravityOrigin(): PointF? {
        if (!button.isAttachedToWindow || !ValueAnimator.areAnimatorsEnabled()) return null
        val pair = IntArray(2)
        button.getLocationOnScreen(pair)
        return PointF(pair[0] + button.width / 2f, pair[1] + button.height / 2f)
    }

    fun showGravityRipple(origin: PointF, frame: Bitmap?, golden: Boolean = false) {
        if (!button.isAttachedToWindow || !ValueAnimator.areAnimatorsEnabled()) return
        clearGravityRipple()
        val view = GravityRipple(context, origin.x, origin.y, frame, currentPalette, golden) { finished ->
            if (ripple === finished) clearGravityRipple()
        }
        windows.addView(view, GravityRipple.window())
        ripple = view
    }

    private fun clearGravityRipple() {
        val view = ripple ?: return
        ripple = null
        if (view.isAttachedToWindow) windows.removeViewImmediate(view)
    }

    fun finishSaving(saved: Boolean, frames: List<Bitmap> = emptyList(), print: Boolean = false) {
        savedText = if (print) "PRINT SALVO!" else "CLIPE SALVO!"
        if (!button.isAttachedToWindow) return
        val revealDelay = button.finishSaving(saved, frames)
        saving = false
        resumeAt = SystemClock.uptimeMillis() + if (saved) revealDelay + FEEDBACK_MS + RETURN_MS else 450L
        if (saved) button.postDelayed(reveal, revealDelay)
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        val slop = ViewConfiguration.get(button.context).scaledTouchSlop
        var touchX = 0f
        var touchY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        var lastDragX = 0f
        button.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touching = true
                    touchX = event.rawX
                    lastDragX = event.rawX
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
                        closeMenu()
                        button.drag(event.rawX - lastDragX)
                        val screen = view.resources.displayMetrics
                        layout.x = (startX + dx.roundToInt()).coerceIn(0, (screen.widthPixels - layout.width).coerceAtLeast(0))
                        layout.y = (startY + dy.roundToInt()).coerceIn(0, (screen.heightPixels - layout.height).coerceAtLeast(0))
                        windows.updateViewLayout(view, layout)
                    }
                    lastDragX = event.rawX
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    touching = false
                    resumeAt = maxOf(resumeAt, SystemClock.uptimeMillis() + 560L)
                    button.endDrag()
                    if (event.actionMasked == MotionEvent.ACTION_UP && !dragging) view.performClick()
                }
            }
            true
        }
        button.addOnAttachStateChangeListener(attachListener)
        try {
            windows.addView(button, layout)
            windowAdded = true
        } catch (failure: Exception) {
            button.removeOnAttachStateChangeListener(attachListener)
            throw failure
        }
    }

    private fun showSavedLabel() {
        if (!button.isAttachedToWindow) return
        clearFeedback()
        if (goldOnSave) {
            gravityOrigin()?.let { origin -> runCatching { showGravityRipple(origin, null, golden = true) } }
        }
        val width = dp(144)
        val height = dp(44)
        val labels = WindowManager.LayoutParams(width, height, layout.type,
            layout.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = layout.gravity
            // Keep the feedback window below Android's touch-obscuring opacity threshold.
            alpha = 0.65f
            x = (layout.x + (layout.width - width) / 2)
                .coerceIn(0, (context.resources.displayMetrics.widthPixels - width).coerceAtLeast(0))
            y = (layout.y + (layout.height - height) / 2)
                .coerceIn(0, (context.resources.displayMetrics.heightPixels - height).coerceAtLeast(0))
        }
        val label = TextView(context).apply {
            text = savedText
            background = null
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
                                    label.animate().alpha(0f).translationY(-dp(6).toFloat()).setStartDelay(950)
                                        .setDuration(260).withEndAction { if (feedback === label) clearFeedback() }.start()
                                }
                            }.start()
                    }
                }.start()
        } else {
            label.postDelayed({ if (feedback === label) clearFeedback() }, FEEDBACK_MS)
        }
    }

    private fun clearFeedback() {
        val label = feedback ?: return
        feedback = null
        label.animate().cancel()
        if (label.isAttachedToWindow) windows.removeViewImmediate(label)
    }

    fun close() {
        updateMotion(false)
        closeMenu()
        clearGravityRipple()
        button.removeCallbacks(reveal)
        clearFeedback()
        button.removeOnAttachStateChangeListener(attachListener)
        if (windowAdded) {
            windowAdded = false
            windows.removeViewImmediate(button)
        }
    }

    internal class BlackHole(context: Context, initialPalette: Palette) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val orbit = RectF()
        private val tile = RectF()
        private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var frames = emptyList<Bitmap>()
        private var orbitIntro = 0L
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
        private var dragging = false
        private var dragTilt = 0f
        private var dragTarget = 0f
        private var savedAt: Long? = null

        fun drag(delta: Float) {
            dragging = true
            dragTarget = (delta / resources.displayMetrics.density * 0.8f).coerceIn(-11f, 11f)
            invalidate()
        }

        fun endDrag() {
            dragging = false
            dragTarget = 0f
            invalidate()
        }

        fun startSaving() {
            savedAt = null
            frames = emptyList()
            savingSince = SystemClock.uptimeMillis()
            invalidate()
        }

        fun finishSaving(saved: Boolean, tiles: List<Bitmap> = emptyList()): Long {
            savingSince = null
            val animated = ValueAnimator.areAnimatorsEnabled()
            frames = if (saved && animated) tiles else emptyList()
            orbitIntro = if (frames.isEmpty()) 0L else FRAME_ORBIT_MS
            savedAt = if (saved) SystemClock.uptimeMillis() else null
            invalidate()
            if (saved && !animated) postInvalidateDelayed(FEEDBACK_MS)
            return if (animated) orbitIntro + IMPLODE_MS else 0L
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
            val sinceSave = savedAt?.let { now - it }
            val successAge = sinceSave?.takeIf { it < FEEDBACK_MS + orbitIntro }
            val returnProgress = sinceSave?.takeIf { animated && it >= FEEDBACK_MS + orbitIntro }
                ?.let { ((it - FEEDBACK_MS - orbitIntro).toFloat() / RETURN_MS).coerceIn(0f, 1f) }
                ?: 1f
            if (successAge == null && frames.isNotEmpty()) frames = emptyList()
            val collapse = successAge?.let {
                ((it - orbitIntro).coerceAtLeast(0L).toFloat() / IMPLODE_MS).coerceAtMost(1f)
            }
            val delta = (now - lastFrame).coerceIn(0L, 50L)
            lastFrame = now
            if (animated) {
                dragTilt += (dragTarget - dragTilt) * (delta / 75f).coerceAtMost(1f)
                val speed = when {
                    successAge != null -> 0.65f
                    savingAge != null -> 0.49f
                    else -> 0.08f
                }
                angle = (angle + delta * speed) % 360f
            }
            if (animated && isShown) postInvalidateOnAnimation()
            if (collapse != null && (!animated || collapse >= 1f)) return

            val scale = when {
                !animated -> 1f
                collapse != null -> 1.08f * (1f - collapse) * (1f - collapse)
                savingAge != null && savingAge < 100 -> 1f + 0.23f * savingAge / 100f
                savingAge != null && savingAge < 240 -> 1.23f - 0.13f * (savingAge - 100) / 140f
                savingAge != null -> 1.10f
                else -> 1f - (1f - returnProgress) * (1f - returnProgress) * (1f - returnProgress)
            }
            if (scale <= 0f) return
            val openingTilt = savingAge?.let { (it.toFloat() / 165f).coerceIn(0f, 1f) }
            val tilt = when {
                !animated -> 27f
                successAge != null -> -27f
                openingTilt != null -> 27f - 54f * openingTilt * openingTilt * (3f - 2f * openingTilt)
                else -> -27f + 54f * returnProgress
            } + 5f * sin(angle * PI.toFloat() / 180f) +
                (if (animated) dragTilt + if (dragging) 3f * sin(now % 360 / 360f * 2f * PI.toFloat()) else 0f else 0f)

            canvas.save()
            canvas.translate(width / 2f, height / 2f)
            val unit = minOf(width, height) / 60f * scale
            canvas.scale(unit, unit)
            paint.style = Paint.Style.FILL
            paint.shader = glow
            canvas.drawCircle(0f, 0f, 24f, paint)
            paint.shader = null

            canvas.save()
            canvas.rotate(tilt)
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
            if (frames.isNotEmpty()) {
                canvas.save()
                canvas.rotate(tilt)
                drawFrames(canvas, orbitAngle, collapse ?: 0f)
                canvas.restore()
            }
            canvas.restore()
        }

        private fun drawFrames(canvas: Canvas, degrees: Float, collapse: Float) {
            val radius = 1f - collapse * 0.55f
            frames.forEachIndexed { index, bitmap ->
                val radians = (degrees + index * 360f / frames.size) * PI.toFloat() / 180f
                val x = 18.5f * cos(radians) * radius
                val y = 11.5f * sin(radians) * radius
                val halfWidth = 6.5f + 1.2f * sin(radians)
                val halfHeight = halfWidth * bitmap.height / bitmap.width
                tile.set(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight)
                tilePaint.alpha = (255 * (1f - collapse)).toInt()
                canvas.drawBitmap(bitmap, null, tile, tilePaint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.7f
                paint.color = palette.highlight.toInt()
                paint.alpha = tilePaint.alpha
                canvas.drawRect(tile, paint)
            }
            paint.alpha = 255
        }
    }

    internal companion object {
        private const val FRAME_ORBIT_MS = 520L
        const val IMPLODE_MS = 180L
        const val FEEDBACK_MS = 1690L
        private const val RETURN_MS = 330L
    }
}
