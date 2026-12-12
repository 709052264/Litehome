package com.lite.launcher

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.sin

/** Four little equaliser bars. Dance while [playing], settle flat when not. Only redraws while moving. */
class EqView(c: Context) : View(c) {
    private val d = c.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val speed = floatArrayOf(5.3f, 7.4f, 4.4f, 6.5f)
    private val phase = floatArrayOf(0f, 1.9f, 3.4f, 4.9f)
    private var t = 0f
    private var level = 0f // 0 flat .. 1 full dance
    private var last = 0L
    var playing = false
        set(v) { field = v; if (v) { last = 0L; invalidate() } }

    override fun onDraw(cv: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L) 0.016f else ((now - last) / 1000f).coerceAtMost(0.05f)
        last = now
        t += dt
        level = if (playing) minOf(1f, level + dt * 4f) else maxOf(0f, level - dt * 3f)
        val bw = 3f * d; val gap = 2.5f * d
        val total = 4 * bw + 3 * gap
        val x0 = (width - total) / 2f
        val h = height.toFloat()
        val minH = 3f * d
        for (i in 0 until 4) {
            val w = 0.5f + 0.5f * sin(t * speed[i] + phase[i])
            val bh = minH + (h - minH) * level * (0.25f + 0.75f * w)
            val x = x0 + i * (bw + gap)
            cv.drawRoundRect(x, (h - bh) / 2f, x + bw, (h + bh) / 2f, bw / 2, bw / 2, p)
        }
        if (playing || level > 0f) postInvalidateOnAnimation() else last = 0L
    }
}
