package com.lite.launcher

import android.graphics.*
import android.graphics.drawable.Drawable

/** The glass edge, shared by the dock icons and the cards so they always match. */
object Glass {
    private fun white(a: Float) = Color.argb(a.toInt().coerceIn(0, 255), 255, 255, 255)

    /** The old dock-icon glow: soft shine over the top half + thin rim brightest at top-left. Draw last. */
    fun overlay(c: Canvas, path: Path, r: RectF, stroke: Float, rimA: Int, shineA: Int) {
        c.save()
        c.clipPath(path)
        val half = r.top + r.height() * 0.5f
        c.drawRect(r.left, r.top, r.right, half, Paint().apply {
            shader = LinearGradient(0f, r.top, 0f, half, white(shineA.toFloat()), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        })
        c.restore()
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke
            shader = LinearGradient(r.left, r.top, r.right, r.bottom, white(rimA.toFloat()), white(rimA * 0.17f), Shader.TileMode.CLAMP)
        })
    }
}

/** Dark glass fill + the shared glass edge. Used as the background of cards and the search bar. */
class GlassDrawable(
    private val radius: Float,
    private val stroke: Float,
    private val deep: Boolean = false,
    private val rim: Int = 150,
    private val shine: Int = 60,
    private val edge: Boolean = true
) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = Path()

    override fun onBoundsChange(b: Rect) {
        val i = if (edge) stroke / 2f else 0f
        rect.set(b.left + i, b.top + i, b.right - i, b.bottom - i)
        path.reset()
        val r = minOf(radius, rect.height() / 2f)
        path.addRoundRect(rect, r, r, Path.Direction.CW)
        val top = if (deep) Color.argb(165, 50, 50, 54) else Color.argb(130, 16, 16, 18)
        val bot = if (deep) Color.argb(185, 10, 10, 12) else Color.argb(130, 16, 16, 18)
        fill.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, top, bot, Shader.TileMode.CLAMP)
    }

    override fun draw(c: Canvas) {
        if (rect.isEmpty) return
        c.drawPath(path, fill)
        if (edge) Glass.overlay(c, path, rect, stroke, rim, shine)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
