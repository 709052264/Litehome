package com.lite.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.ViewGroup
import android.view.ViewParent
import android.widget.ImageView

/**
 * An app icon that can carry a round count badge hanging over its top right corner, partly outside the icon, like the
 * badges of Lawnchair or stock Android: how many notifications the app has showing.
 */
class BadgeIconView(ctx: Context) : ImageView(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE5484D.toInt() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x99000000.toInt(); strokeWidth = 1.2f * d }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val box = RectF()

    /** 0 = no badge. */
    var count = 0
        set(v) { if (v != field) { field = v; invalidate() } }

    /** The badge sticks out of the icon, so the row and the column around it must not clip it. */
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        var p: ViewParent? = parent
        var n = 0
        while (n < 2) {
            val g = p as? ViewGroup ?: break
            g.clipChildren = false
            p = g.parent
            n++
        }
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        if (count <= 0 || width <= 0) return
        val label = if (count > 99) "99+" else count.toString()
        val h = (width * 0.48f).coerceIn(17f * d, 24f * d) // the badge is a circle this wide (only "99+" becomes a wider pill)
        text.textSize = h * 0.62f
        val w = if (label.length > 2) text.measureText(label) + h * 0.5f else h
        val right = width + 0.28f * h // about a quarter of the badge hangs out to the right ...
        val top = -0.28f * h // ... and above the icon
        box.set(right - w, top, right, top + h)
        c.drawRoundRect(box, h / 2f, h / 2f, fill)
        c.drawRoundRect(box, h / 2f, h / 2f, ring)
        c.drawText(label, box.centerX(), box.centerY() - (text.ascent() + text.descent()) / 2f, text)
    }
}
