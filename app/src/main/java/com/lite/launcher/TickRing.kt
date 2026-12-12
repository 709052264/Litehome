package com.lite.launcher

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.*

/** A ring of little ticks that light up with progress, a soft shimmer running around it and a big number in the middle. */
class TickRing(c: Context) : View(c) {
    private val d = c.resources.displayMetrics.density
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; color = Color.WHITE }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD) }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 255, 255, 255); textAlign = Paint.Align.CENTER; letterSpacing = 0.12f }
    private val t0 = SystemClock.uptimeMillis()
    var progress = 0f
    var bigText: String? = null   // null = show the percentage
    var smallText = ""
    var spin = false              // keep the shimmer running even at 100%

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val cx = w / 2; val cy = h / 2
        val r = min(w, h) * 0.40f
        val n = 72
        val t = (SystemClock.uptimeMillis() - t0) / 1000f
        val shimmer = (t * 0.55f) % 1f
        tick.strokeWidth = 3.2f * d
        for (i in 0 until n) {
            val f = i / n.toFloat()
            val a = Math.toRadians((f * 360.0 - 90.0))
            val lit = f <= progress
            var dist = abs(f - shimmer); dist = min(dist, 1f - dist)
            val glow = exp(-(dist * dist) / 0.0035f)
            val alpha = if (lit) (200 + 55 * glow).toInt() else (34 + 60 * glow * (if (spin || progress < 1f) 1f else 0f)).toInt()
            val len = (if (lit) 13f else 9f) * d + glow * 6f * d
            tick.alpha = alpha.coerceIn(0, 255)
            val r0 = r - len / 2; val r1 = r + len / 2
            cv.drawLine(cx + cos(a).toFloat() * r0, cy + sin(a).toFloat() * r0, cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1, tick)
        }
        big.textSize = r * 0.78f
        val txt = bigText ?: (progress * 100).toInt().toString()
        cv.drawText(txt, cx, cy + big.textSize * 0.34f, big)
        if (smallText.isNotEmpty()) { small.textSize = 13f * d; cv.drawText(smallText.uppercase(), cx, cy + r * 0.62f, small) }
        postInvalidateOnAnimation()
    }
}
