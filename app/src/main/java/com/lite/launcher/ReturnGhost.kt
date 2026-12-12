package com.lite.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * The "app collapses back" effect, drawn on top of the home screen when you come back from an app: a dark window with the
 * app's icon in it shrinks from the whole screen into [toRect] and turns into the icon.
 * With [vanish] set, [toRect] is not an icon on the screen but a spot (the home bar): the window shrinks there and fades out.
 * Drawn by hand (no layout per frame), progress 0..1.
 */
class ReturnGhost(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f * d }
    private val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private val dst = RectF()

    var icon: Bitmap? = null
    var fromRect = RectF()
    var toRect = RectF()
    var vanish = false
    var fromRadius = 28f * d
    var toRadius = 12f * d
    var progress = 0f
        set(v) { field = v; invalidate() }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    override fun onDraw(c: Canvas) {
        val t = progress.coerceIn(0f, 1f)
        box.set(lerp(fromRect.left, toRect.left, t), lerp(fromRect.top, toRect.top, t), lerp(fromRect.right, toRect.right, t), lerp(fromRect.bottom, toRect.bottom, t))
        val r = lerp(fromRadius, toRadius, t)
        val appear = (t / 0.15f).coerceIn(0f, 1f) // fades in over the first moment, so nothing pops onto the screen
        val tail = if (vanish) 1f - ((t - 0.85f) / 0.15f).coerceIn(0f, 1f) else 1f // a vanishing window stays in view until the very end, then fades
        val keep = if (vanish) 1f - 0.55f * t else 1f - t // how much of the dark window is left: one heading for the home bar stays visible on the way
        body.color = Color.argb((255 * 0.6f * keep * appear * tail).toInt(), 12, 12, 14)
        c.drawRoundRect(box, r, r, body)
        rim.color = Color.argb((255 * 0.22f * keep * appear * tail).toInt(), 255, 255, 255)
        c.drawRoundRect(box, r, r, rim)
        val bmp = icon ?: return
        val s = lerp(72f * d, toRect.width(), t) // the icon grows from a small logo to exactly the icon's size
        dst.set(box.centerX() - s / 2f, box.centerY() - s / 2f, box.centerX() + s / 2f, box.centerY() + s / 2f)
        img.alpha = (255 * appear * tail).toInt()
        c.drawBitmap(bmp, null, dst, img)
    }
}
