package com.lite.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.ImageView

/** An app icon that can carry a small round count badge at its top right: how many notifications the app has showing. */
class BadgeIconView(ctx: Context) : ImageView(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE5484D.toInt() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x99000000.toInt(); strokeWidth = 1.2f * d }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val box = RectF()

    /** 0 = no badge. */
    var count = 0
        set(v) { if (v != field) { field = v; invalidate() } }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        if (count <= 0 || width <= 0) return
        val label = if (count > 99) "99+" else count.toString()
        val h = (width * 0.38f).coerceIn(14f * d, 19f * d) // grows a little with the icon
        text.textSize = h * 0.64f
        val w = maxOf(h, text.measureText(label) + h * 0.55f)
        box.set(width - w - 1f * d, 1f * d, width - 1f * d, 1f * d + h)
        c.drawRoundRect(box, h / 2f, h / 2f, fill)
        c.drawRoundRect(box, h / 2f, h / 2f, ring)
        c.drawText(label, box.centerX(), box.centerY() - (text.ascent() + text.descent()) / 2f, text)
    }
}
