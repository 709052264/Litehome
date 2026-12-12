package com.lite.launcher

import android.content.Context
import android.graphics.*
import android.widget.ScrollView

/** A ScrollView whose content fades out softly at its real top and bottom edges (no hard cut). */
class FadeScrollView(c: Context) : ScrollView(c) {
    var fadeTop = 0f
    var fadeBottom = 0f
    private val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    override fun dispatchDraw(cv: Canvas) {
        if (fadeTop <= 0f && fadeBottom <= 0f) { super.dispatchDraw(cv); return }
        // inside a scrolled view the canvas is in content coordinates: the visible window starts at scrollY
        val w = width.toFloat(); val h = height.toFloat(); val y0 = scrollY.toFloat()
        val sc = cv.saveLayer(0f, y0, w, y0 + h, null)
        super.dispatchDraw(cv)
        if (fadeBottom > 0f) {
            p.shader = LinearGradient(0f, y0 + h - fadeBottom, 0f, y0 + h, 0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP)
            cv.drawRect(0f, y0 + h - fadeBottom, w, y0 + h, p)
        }
        if (fadeTop > 0f) {
            p.shader = LinearGradient(0f, y0, 0f, y0 + fadeTop, 0xFF000000.toInt(), 0x00000000, Shader.TileMode.CLAMP)
            cv.drawRect(0f, y0, w, y0 + fadeTop, p)
        }
        cv.restoreToCount(sc)
    }
}
