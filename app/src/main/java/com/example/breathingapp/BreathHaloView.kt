package com.example.breathingapp

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Transparent 300-unit stage. The host owns the timer, the phase and the session clock. */
class BreathHaloView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private var expansion = 0f
    private var progress = 0f
    private var playing = false
    private var idle = true
    private var reduced = false
    private var visible = false
    private var systemMotion = true
    private var lastTick = 0L
    private var time = 0f
    private val motion get() = systemMotion && !reduced

    // Only the resting flower needs its own clock. Session frames arrive through show().
    private val restFrame = object : Runnable {
        override fun run() {
            if (!idle || !motion || !visible || !hasWindowFocus()) return
            tick()
            invalidate()
            postOnAnimationDelayed(this, 50L)
        }
    }

    fun show(expansion: Float, phaseProgress: Float, playing: Boolean, idle: Boolean, reducedMotion: Boolean) {
        val resting = idle && !playing
        val changed = resting != this.idle || playing != this.playing || reduced != reducedMotion
        if (!changed && !playing) return
        this.idle = resting
        this.playing = playing
        reduced = reducedMotion
        if (changed) syncClock()
        if (!motion && !changed) return
        if (playing && motion && visible && hasWindowFocus()) tick()
        // Record the last sample on pause as well, e.g. when restoring a paused session.
        this.expansion = expansion.coerceIn(0f, 1f)
        progress = phaseProgress.coerceIn(0f, 1f)
        invalidate()
    }

    private fun tick() {
        val now = SystemClock.uptimeMillis()
        if (lastTick != 0L) time += (now - lastTick).coerceAtMost(120L) * .001f
        lastTick = now
    }

    private fun syncClock() {
        removeCallbacks(restFrame)
        lastTick = 0L
        if (!visible || !hasWindowFocus()) return
        systemMotion = if (Build.VERSION.SDK_INT >= 26) {
            ValueAnimator.areAnimatorsEnabled()
        } else {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }
        if (idle && motion) postOnAnimationDelayed(restFrame, 50L)
        invalidate()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        visible = isVisible
        syncClock()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        syncClock()
    }

    override fun onDetachedFromWindow() {
        visible = false
        removeCallbacks(restFrame)
        super.onDetachedFromWindow()
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    // Local petal coordinates run from the stem at (0, 0) to the tip at (4, -100).
    // Two independently curved sides and a turned lip catch light at different angles.
    private val petal = Path().apply {
        moveTo(0f, 0f)
        cubicTo(-17f, -15f, -49f, -28f, -38f, -59f)
        cubicTo(-30f, -81f, -9f, -81f, 4f, -100f)
        cubicTo(7f, -82f, 41f, -71f, 38f, -43f)
        cubicTo(36f, -21f, 16f, -7f, 0f, 0f)
        close()
    }
    private val fold = Path().apply {
        moveTo(4f, -100f)
        cubicTo(-8f, -75f, -48f, -48f, 0f, 0f)
        cubicTo(-17f, -15f, -49f, -28f, -38f, -59f)
        cubicTo(-30f, -81f, -9f, -81f, 4f, -100f)
        close()
    }
    private val filaments = Path().apply {
        for (k in 0..4) {
            moveTo(4f, -100f)
            cubicTo(7f + k * .6f, -81f, 40f - k * k * .9f, -70f, 38f - k * k * 1.3f, -43f)
            cubicTo(36f - k * k * 1.45f, -21f, 16f - k * 2.7f, -7f, 0f, 0f)
        }
        moveTo(4f, -100f)
        cubicTo(-10f, -78f, -28f, -78f, -34f, -55f)
        cubicTo(-39f, -33f, -15f, -12f, 0f, 0f)
    }

    private fun light(radius: Float, vararg colors: Long) = RadialGradient(
        0f, 0f, radius, IntArray(colors.size) { colors[it].toInt() }, null, Shader.TileMode.CLAMP
    )

    private fun silk(vararg colors: Long) = LinearGradient(
        -40f, -65f, 39f, -42f, IntArray(colors.size) { colors[it].toInt() }, null, Shader.TileMode.CLAMP
    )

    private val aura = light(149f, 0x00176171, 0x4235b6bd, 0x7225bfb3, 0x001cb6ad)
    private val moon = light(57f, 0x6effcd92, 0x22ffd994, 0x00ffd698)
    private val deep = silk(0xb6ccfff3, 0x8254e1d4, 0x7721819b, 0xb0074b65, 0x86339eb0, 0xac8df9de)
    private val jade = silk(0xcffffde7, 0xa7a7ffe9, 0xb142b3b5, 0xc00b657a, 0x9d42d9cf, 0xbafff6cc)
    private val dawn = silk(0xebfff5d7, 0xb7ffce97, 0x97e9edd1, 0xa54099a0, 0xb582dcca, 0xc6ffeabf)
    private val pearl = silk(0x68efffff, 0x2794ede4, 0x621d838e, 0x993fb6ae, 0xa9fdfacb, 0x44fcf5cb)
    private val lip = LinearGradient(
        0f, -100f, -23f, -9f,
        intArrayOf(0xd5fff8d3.toInt(), 0x5fe3ffef, 0x032faab2, 0x9322bebe.toInt()),
        null, Shader.TileMode.CLAMP
    )
    private val shine = LinearGradient(
        0f, -100f, 0f, 0f,
        intArrayOf(0xfffff7d7.toInt(), 0xcfe9fff8.toInt(), 0x779cf4e9, 0x0089e5dd),
        null, Shader.TileMode.CLAMP
    )
    private val core = RadialGradient(
        0f, 0f, 73f,
        intArrayOf(0xff0d2c37.toInt(), 0xff092932.toInt(), 0xff0b333d.toInt(),
            0xff16505b.toInt(), 0x74125562, 0x00155e63),
        floatArrayOf(0f, .64f, .852f, .89f, .94f, 1f), Shader.TileMode.CLAMP
    )
    private val phaseLight = SweepGradient(0f, 0f, intArrayOf(
        0xffffdfb1.toInt(), 0xffdeffea.toInt(), 0xff85f9e2.toInt(), 0xffffdfb1.toInt()
    ), null)
    private val spark = light(1f, 0xfffff9d9, 0x70ffd397, 0x22ffc77b, 0x00ffcb86)

    private fun brush(shader: Shader, alpha: Int = 255, stroke: Float = 0f): Paint {
        paint.shader = shader
        paint.alpha = alpha
        paint.style = if (stroke > 0f) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = stroke
        return paint
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = min(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom) / 300f
        if (scale <= 0f) return
        canvas.save()
        canvas.translate((width + paddingLeft - paddingRight) / 2f, (height + paddingTop - paddingBottom) / 2f)
        canvas.scale(scale, scale)
        val t = if (motion) time else 0f
        val bloom = when {
            !motion -> .72f
            idle -> .66f + .11f * sin(t * .78f)
            else -> expansion
        }
        canvas.drawCircle(0f, 0f, 149f, brush(aura, 142 + (100 * bloom).toInt()))
        canvas.save()
        canvas.translate(0f, -83f - 9f * bloom)
        canvas.scale(1.55f, 1f)
        canvas.drawCircle(0f, 0f, 57f, brush(moon))
        canvas.restore()
        for (tier in 0..2) petals(canvas, tier, bloom, t)
        particles(canvas, bloom, t)
        canvas.drawCircle(0f, 0f, 73f, brush(core))
        canvas.drawCircle(0f, 0f, 64.5f, brush(phaseLight, 122, .6f))
        if (!idle && motion) {
            canvas.save()
            canvas.rotate(-90f)
            canvas.drawArc(-64.5f, -64.5f, 64.5f, 64.5f, 0f, 360f * progress, false, brush(phaseLight, 246, 1.1f))
            canvas.rotate(progress * 360f)
            glint(canvas, 64.5f, 0f, 5f, 255)
            canvas.restore()
        }
        canvas.restore()
    }

    private fun petals(c: Canvas, tier: Int, bloom: Float, t: Float) {
        // Counter-rotation opens the spaces between petals as the outer row unfolds.
        val spread = 1f - bloom
        val offset = when (tier) {
            0 -> -7f * spread
            1 -> 18f + 8f * spread
            else -> 6f - 13f * spread
        }
        val width = when (tier) {
            0 -> .84f + .23f * bloom
            1 -> .74f + .22f * bloom
            else -> .68f + .13f * bloom
        }
        val length = when (tier) {
            0 -> .53f + .25f * bloom
            1 -> .435f + .195f * bloom
            else -> .28f + .11f * bloom
        }
        for (i in 0 until 10) {
            val sway = sin(t * .52f + i * 1.885f + tier)
            val tilt = if (tier == 1) -1f else 1f
            val warm = i == 0 || i == 9 || (tier == 0 && i == 1)
            val color = when {
                tier == 2 -> pearl
                warm -> dawn
                tier == 0 -> deep
                else -> jade
            }
            c.save()
            c.rotate(i * 36f + offset + sway * 1.3f)
            c.translate(0f, -56f)
            c.rotate(tilt * (3f + 17f * spread + 2f * sway))
            c.scale(tilt * width, length * (1f + sway * .025f))
            c.drawPath(petal, brush(color))
            c.drawPath(fold, brush(lip, if (tier == 2) 145 else 212))
            c.drawPath(filaments, brush(shine, if (tier == 1) 129 else 80, .58f))
            c.drawPath(petal, brush(shine, if (tier == 0) 195 else 233, 1.04f))
            c.restore()
        }
    }

    private fun particles(c: Canvas, bloom: Float, t: Float) {
        for (i in 0 until 34) {
            val pulse = sin(t * .9f + i * 3.67f)
            val angle = i * 2.4f + t * (if (i % 2 == 0) .013f else -.018f)
            val r = 98f + bloom * 18f + (i * 17 % 25) + pulse * 3f
            val size = if (i % 5 == 0) 3.75f else 1.85f
            glint(c, r * cos(angle), r * sin(angle), size, 159 + (86f * pulse).toInt())
        }
    }

    private fun glint(c: Canvas, x: Float, y: Float, size: Float, alpha: Int) {
        c.save()
        c.translate(x, y)
        c.scale(size, size)
        c.drawCircle(0f, 0f, 1f, brush(spark, alpha))
        c.restore()
    }
}
