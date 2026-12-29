package com.example.breathingapp

import android.content.Context
import android.graphics.*
import android.graphics.drawable.*
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.*
import kotlin.math.roundToInt

internal const val NIGHT = 0xff071522.toInt()
internal const val INK = 0xff0b2829.toInt()
internal const val PAPER = 0xfff9f6ed.toInt()
internal const val QUIET = 0xffbdd4d5.toInt()
internal const val SEA = 0xff98f2d9.toInt()
internal const val GOLD = 0xffffd497.toInt()
internal const val GLASS = 0x99112633.toInt()
internal const val MATCH = -1
internal const val WRAP = -2

internal fun Context.dp(value: Int) = (resources.displayMetrics.density * value).roundToInt()
internal fun Context.tile(fill: Int = GLASS, radius: Int = 22, line: Int = 0x32e7ffff) =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radius).toFloat()
        setColor(fill)
        if (line != 0) setStroke(dp(1),line)
    }
internal fun Context.surface(body: GradientDrawable) =
    RippleDrawable(ColorStateList.valueOf(0x40ffffff),body,null)

internal fun Context.copyText(value: String, size: Float = 15f, ink: Int = PAPER,
                              bold: Boolean = false, align: Int = Gravity.CENTER) = TextView(this).apply {
    text = value
    setTextColor(ink)
    gravity = align or Gravity.CENTER_VERTICAL
    setTextSize(TypedValue.COMPLEX_UNIT_SP,size)
    typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
    includeFontPadding = false
}

internal fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
internal fun Context.line() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
internal fun LinearLayout.put(v: View, w: Int = MATCH, h: Int = WRAP,
                              top: Int = 0, weight: Float = 0f, gap: Int = 0) {
    addView(v,LinearLayout.LayoutParams(
        if (w > 0) context.dp(w) else w,if (h > 0) context.dp(h) else h,weight
    ).apply { topMargin = context.dp(top); marginStart = context.dp(gap) })
}

internal fun View.click(description: String? = null, action: () -> Unit) {
    if (description != null) contentDescription = description
    isFocusable = true
    setOnClickListener { action() }
}

internal fun Context.action(text: String, primary: Boolean = false, run: () -> Unit) =
    copyText(text,17f,if (primary) INK else PAPER,true).apply {
        minHeight = dp(55)
        setPadding(dp(12),dp(13),dp(12),dp(13))
        background = surface(if (primary) tile(SEA,28,0).apply {
            orientation = GradientDrawable.Orientation.TL_BR
            colors = intArrayOf(0xffd5ffea.toInt(),0xff98ebd8.toInt(),0xff82dbda.toInt())
        } else tile(GLASS,28))
        click(action=run)
    }

internal enum class Mark { SOUND, SILENT, STATS, SETTINGS, LEAF, DOWN, TICK, RESTART }

internal class Glyph(context: Context, var mark: Mark, var tint: Int = PAPER) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.65f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val p = Path()
    override fun onDraw(c: Canvas) {
        val s = minOf(width-paddingLeft-paddingRight,height-paddingTop-paddingBottom)/24f
        if (s <= 0f) return
        c.translate((width-24*s)/2,(height-24*s)/2)
        c.scale(s,s)
        paint.color = tint
        p.reset()
        when (mark) {
            Mark.STATS -> {
                for ((x,y) in listOf(4f to 13f,9f to 7f,14f to 11f,19f to 4f))
                    c.drawLine(x,y,x,20f,paint)
            }
            Mark.SETTINGS -> for ((y,x) in listOf(6f to 8f,12f to 16f,18f to 10f)) {
                c.drawLine(3f,y,x-2.3f,y,paint)
                c.drawLine(x+2.3f,y,21f,y,paint)
                c.drawCircle(x,y,2.3f,paint)
            }
            Mark.LEAF -> {
                repeat(3) { i ->
                    p.reset()
                    p.moveTo(12f,20f)
                    p.cubicTo(5f,14f,9f,7f,12f,3f)
                    p.cubicTo(15f,7f,19f,14f,12f,20f)
                    c.save()
                    c.rotate((i-1)*37f,12f,20f)
                    c.drawPath(p,paint)
                    c.restore()
                }
            }
            Mark.DOWN -> { p.moveTo(5f,9f); p.lineTo(12f,16f); p.lineTo(19f,9f) }
            Mark.TICK -> { p.moveTo(4f,13f); p.lineTo(9f,18f); p.lineTo(20f,6f) }
            Mark.RESTART -> {
                c.drawArc(4f,4f,20f,20f,-132f,295f,false,paint)
                p.moveTo(5.5f,3f);p.lineTo(5.5f,7f);p.lineTo(10f,7f)
            }
            else -> {
                p.moveTo(11f,4.5f);p.lineTo(6f,9f);p.lineTo(3f,9f)
                p.lineTo(3f,15f);p.lineTo(6f,15f);p.lineTo(11f,19.5f);p.close()
                if (mark == Mark.SOUND) {
                    c.drawArc(6f,5.5f,18f,18.5f,-43f,86f,false,paint)
                    c.drawArc(3f,2f,21.5f,22f,-42f,84f,false,paint)
                } else {
                    c.drawLine(16f,10f,21f,15f,paint)
                    c.drawLine(16f,15f,21f,10f,paint)
                }
            }
        }
        c.drawPath(p,paint)
    }
}

internal fun Context.icon(mark: Mark, hint: String, run: () -> Unit) = Glyph(this,mark).apply {
    val pad = dp(13)
    setPadding(pad,pad,pad,pad)
    background = surface(tile(0x88112431.toInt(),25))
    click(hint,run)
}

internal class PhaseStrip(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var rhythm: Rhythm? = null
    private var phase = -1
    private var fraction = 0f
    fun display(value: Rhythm, active: Int, progress: Float) {
        rhythm = value
        phase = active
        fraction = progress
        invalidate()
    }
    override fun onDraw(c: Canvas) {
        val pattern = rhythm ?: return
        val h = height.toFloat()
        val gap = context.dp(5).toFloat()
        val available = width - gap * (pattern.phases.size-1)
        var x = 0f
        pattern.phases.forEachIndexed { i, item ->
            val end = x + available * item.duration / pattern.cycle
            val tint = when(item.breath) {
                Breath.IN -> SEA
                Breath.OUT -> 0xff92d4fb.toInt()
                else -> GOLD
            }
            paint.color = tint
            paint.alpha = if (phase < 0 || i < phase) 225 else 65
            c.drawRoundRect(x,0f,end,h,h/2,h/2,paint)
            if (i == phase) {
                paint.color = tint
                c.drawRoundRect(x,0f,x+(end-x)*fraction,h,h/2,h/2,paint)
            }
            x=end+gap
        }
    }
}
