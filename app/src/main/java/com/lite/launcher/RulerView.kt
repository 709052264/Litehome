package com.lite.launcher

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * A row of 100 thin ticks (1..100). Drag along it to set the value. The ticks never slide sideways:
 * the ones near your finger only rise toward it, and a bubble above shows the exact value.
 */
class RulerView(ctx: Context) : View(ctx) {
    var title = ""
        set(v) { field = v; contentDescription = v }
    var value = 50
        set(v) { field = v.coerceIn(1, 100); invalidate() }
    var onChange: ((Int) -> Unit)? = null

    private val d = ctx.resources.displayMetrics.density
    private var dragging = false
    private var lift = 0f

    /** A shorter ruler (72 dp instead of 108 dp) for windows with many of them. */
    var compact = false
    private var downX = 0f
    private var downY = 0f
    private var horizontal = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = 1.4f * d; strokeCap = Paint.Cap.BUTT }
    private val ttl = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 255, 255, 255); textSize = 13f * d }
    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 15f * d; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.RIGHT }
    private val bub = Paint(Paint.ANTI_ALIAS_FLAG).apply { setShadowLayer(8f * d, 0f, 2f * d, 0x88000000.toInt()) }
    private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(MeasureSpec.getSize(w), ((if (compact) 72f else 108f) * d).toInt()) }

    private fun x0() = 14f * d
    private fun x1() = width - 14f * d
    private fun xOf(v: Float) = x0() + (v - 1f) / 99f * (x1() - x0())
    private fun follow(dist: Float): Float = if (dist >= 9f) 0f else (0.5f * (1f + cos(Math.PI.toFloat() * dist / 9f))).pow(1.3f)

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            // the ticks lift at once; the value waits for a sideways drag or a tap, so a list around the ruler can still scroll up and down
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; horizontal = false; dragging = true; postInvalidateOnAnimation() }
            MotionEvent.ACTION_MOVE -> {
                if (!horizontal && abs(e.x - downX) > slop && abs(e.x - downX) > abs(e.y - downY)) {
                    horizontal = true
                    parent?.requestDisallowInterceptTouchEvent(true) // from here on it is a drag along the ruler
                }
                if (horizontal) setFrom(e.x)
            }
            MotionEvent.ACTION_UP -> {
                if (!horizontal && abs(e.x - downX) <= slop && abs(e.y - downY) <= slop) setFrom(e.x) // a tap sets the value
                dragging = false; postInvalidateOnAnimation()
            }
            MotionEvent.ACTION_CANCEL -> { dragging = false; postInvalidateOnAnimation() }
        }
        return true
    }

    private fun setFrom(x: Float) {
        val v = (1f + (x - x0()) / (x1() - x0()) * 99f).roundToInt().coerceIn(1, 100)
        if (v != value) {
            value = v
            onChange?.invoke(v)
        }
    }

    override fun onDraw(c: Canvas) {
        val target = if (dragging) 1f else 0f
        lift += (target - lift) * 0.3f
        c.drawText(Tr.t(title), 2f * d, 16f * d, ttl)
        c.drawText("$value", width - 2f * d, 17f * d, num)
        val baseY = height - (if (compact) 10f else 12f) * d
        for (v in 1..100) {
            val x = xOf(v.toFloat())
            val f = follow(abs(v - value).toFloat())
            val base = if (v % 10 == 0) 20f else if (v % 5 == 0) 14f else 9f
            val h = (base + lift * (if (compact) 14f else 22f) * f) * d
            tick.alpha = (80 + 175 * f).toInt().coerceIn(0, 255)
            c.drawLine(x, baseY, x, baseY - h, tick) // the x never changes: ticks only rise
        }
        val vx = xOf(value.toFloat())
        if (lift < 0.5f) c.drawCircle(vx, baseY + (if (compact) 6f else 7f) * d, 2.4f * d, dot)
        if (lift > 0.03f) {
            val by = (if (compact) 14f else 36f) * d
            val r = (if (compact) 13f else 17f) * d * (0.6f + 0.4f * lift)
            bub.color = Color.argb((235 * lift).toInt(), 238, 238, 238)
            c.drawCircle(vx, by, r, bub)
            dark.textSize = (if (compact) 12f else 14f) * d * (0.6f + 0.4f * lift)
            c.drawText("$value", vx, by - (dark.ascent() + dark.descent()) / 2, dark)
        }
        if (dragging || abs(target - lift) > 0.02f) postInvalidateOnAnimation()
    }
}
