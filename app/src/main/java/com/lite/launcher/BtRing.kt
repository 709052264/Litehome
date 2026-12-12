package com.lite.launcher

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Ring with a glyph inside (like the battery ring). Turning on draws the ring clockwise; turning off unwinds it clockwise. */
class BtRing(c: Context) : View(c) {
    private val d = c.resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3.5f * d; color = Color.argb(70, 255, 255, 255) }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3.5f * d; strokeCap = Paint.Cap.ROUND; color = Color.WHITE }
    private val rune = Path()
    private val tmpA = Path()
    private val tmpB = Path()
    /** 0 Bluetooth symbol, 1 flashlight, 2 moon (Do Not Disturb). Only used while no glyph bitmap is set. */
    var kind = 0
    private val runePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Color.WHITE }
    private val gp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var glyph: Bitmap? = null
    private var a0 = -90f
    private var sw = 0f
    private var gScale = 1f
    private var gAlpha = 0.55f
    private var anim: ValueAnimator? = null
    var isOn = false
        private set


    fun setGlyph(b: Bitmap?) { glyph = b; invalidate() }

    fun setOn(on: Boolean, animate: Boolean) {
        if (!animate && on == isOn && anim?.isRunning == true) return // already heading there: let it finish
        anim?.cancel()
        isOn = on
        if (!animate) { a0 = -90f; sw = if (on) 360f else 0f; gScale = 1f; gAlpha = if (on) 1f else 0.55f; invalidate(); return }
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (on) 650 else 480
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener {
                val t = it.animatedValue as Float
                if (on) {
                    a0 = -90f; sw = 360f * t; gAlpha = 0.55f + 0.45f * t
                    gScale = if (t < 0.7f) 1f else 1f + 0.18f * sin(((t - 0.7f) / 0.3f * PI).toFloat())
                } else {
                    a0 = -90f + 360f * t; sw = 360f * (1f - t); gAlpha = 1f - 0.45f * t; gScale = 1f
                }
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val cx = w / 2; val cy = h / 2
        val r = min(w, h) / 2 - 2.5f * d
        cv.drawCircle(cx, cy, r, track)
        if (sw > 0.5f) cv.drawArc(cx - r, cy - r, cx + r, cy + r, a0, sw, false, arc)
        if (glyph == null) { // the plain Bluetooth symbol, no circle of its own
            val s = r * 0.5f
            runePaint.strokeWidth = 2.4f * d; runePaint.alpha = (255 * gAlpha).toInt().coerceIn(0, 255)
            rune.reset()
            when (kind) {
                1 -> {
                    rune.moveTo(-0.62f * s, -1.15f * s); rune.lineTo(0.62f * s, -1.15f * s); rune.lineTo(0.38f * s, -0.5f * s); rune.lineTo(-0.38f * s, -0.5f * s); rune.close()
                    rune.addRoundRect(RectF(-0.38f * s, -0.5f * s, 0.38f * s, 1.15f * s), 0.18f * s, 0.18f * s, Path.Direction.CW)
                    rune.moveTo(0f, 0.05f * s); rune.lineTo(0f, 0.4f * s)
                }
                2 -> {
                    tmpA.reset(); tmpA.addCircle(0f, 0f, 1.0f * s, Path.Direction.CW)
                    tmpB.reset(); tmpB.addCircle(0.55f * s, -0.4f * s, 0.85f * s, Path.Direction.CW)
                    rune.op(tmpA, tmpB, Path.Op.DIFFERENCE)
                }
                else -> {
                    rune.moveTo(-0.55f * s, -0.55f * s); rune.lineTo(0.55f * s, 0.55f * s); rune.lineTo(0f, 1.1f * s)
                    rune.lineTo(0f, -1.1f * s); rune.lineTo(0.55f * s, -0.55f * s); rune.lineTo(-0.55f * s, 0.55f * s)
                }
            }
            cv.save(); cv.translate(cx, cy); cv.scale(gScale, gScale); cv.drawPath(rune, runePaint); cv.restore()
        }
        glyph?.let { g ->
            val k = min(r * 1.05f / g.height, r * 1.3f / g.width) * gScale
            val gw = g.width * k; val gh = g.height * k
            gp.alpha = (255 * gAlpha).toInt().coerceIn(0, 255)
            cv.drawBitmap(g, null, RectF(cx - gw / 2, cy - gh / 2, cx + gw / 2, cy + gh / 2), gp)
        }
    }
}
