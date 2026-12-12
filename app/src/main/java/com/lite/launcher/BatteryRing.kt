package com.lite.launcher

import android.content.Context
import android.graphics.*
import android.view.View

/** Ring that fills clockwise with the battery level, battery icon in the middle. */
class BatteryRing(c: Context) : View(c) {
    private var pct = 0
    private val d = c.resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4 * d; color = Color.argb(70, 255, 255, 255) }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4 * d; strokeCap = Paint.Cap.ROUND; color = Color.WHITE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f * d; color = Color.WHITE }

    fun set(p: Int, @Suppress("UNUSED_PARAMETER") charging: Boolean) { pct = p; invalidate() }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val cx = w / 2; val cy = h / 2
        val r = minOf(w, h) / 2 - 3 * d
        cv.drawCircle(cx, cy, r, track)
        cv.drawArc(cx - r, cy - r, cx + r, cy + r, -90f, 360f * pct / 100f, false, arc)
        val bw = r * 0.95f; val bh = r * 0.55f; val l = cx - bw / 2 - d; val t = cy - bh / 2; val ins = 2.5f * d
        cv.drawRoundRect(l, t, l + bw, t + bh, 3 * d, 3 * d, line)
        cv.drawRect(l + bw + 0.5f * d, cy - bh * 0.2f, l + bw + 2.5f * d, cy + bh * 0.2f, fill)
        cv.drawRect(l + ins, t + ins, l + ins + (bw - 2 * ins) * pct / 100f, t + bh - ins, fill)
    }
}
