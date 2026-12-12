package com.lite.launcher

import android.content.Context
import android.graphics.*
import android.view.View

/** Small drawn icons so nothing depends on emoji fonts. 0 prev, 1 next, 2 play, 3 pause, 4 mic, 5 lens, 6 G. */
class GlyphView(c: Context, private var kind: Int, color: Int = Color.WHITE) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    fun setKind(k: Int) { kind = k; invalidate() }

    private fun tri(c: Canvas, tipX: Float, cy: Float, baseX: Float, hh: Float) {
        c.drawPath(Path().apply { moveTo(tipX, cy); lineTo(baseX, cy - hh); lineTo(baseX, cy + hh); close() }, p)
    }

    override fun onDraw(c: Canvas) {
        val u = minOf(width, height).toFloat(); val cx = width / 2f; val cy = height / 2f
        p.style = Paint.Style.FILL
        when (kind) {
            0 -> { c.drawRect(cx - u * .24f, cy - u * .2f, cx - u * .16f, cy + u * .2f, p); tri(c, cx - u * .12f, cy, cx + u * .22f, u * .22f) }
            1 -> { c.drawRect(cx + u * .16f, cy - u * .2f, cx + u * .24f, cy + u * .2f, p); tri(c, cx + u * .12f, cy, cx - u * .22f, u * .22f) }
            2 -> tri(c, cx + u * .22f, cy, cx - u * .16f, u * .24f)
            3 -> { c.drawRect(cx - u * .18f, cy - u * .22f, cx - u * .06f, cy + u * .22f, p); c.drawRect(cx + u * .06f, cy - u * .22f, cx + u * .18f, cy + u * .22f, p) }
            4 -> { // mic: capsule, U holder, stem
                p.strokeCap = Paint.Cap.ROUND
                c.drawRoundRect(cx - u * .11f, cy - u * .34f, cx + u * .11f, cy + u * .06f, u * .11f, u * .11f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = u * 0.09f
                c.drawLine(cx - u * .21f, cy - u * .08f, cx - u * .21f, cy + u * .02f, p)
                c.drawLine(cx + u * .21f, cy - u * .08f, cx + u * .21f, cy + u * .02f, p)
                c.drawArc(cx - u * .21f, cy - u * .17f, cx + u * .21f, cy + u * .21f, 0f, 180f, false, p)
                c.drawLine(cx, cy + u * .21f, cx, cy + u * .33f, p)
                c.drawLine(cx - u * .09f, cy + u * .33f, cx + u * .09f, cy + u * .33f, p)
            }
            5 -> { // lens: four corner brackets + ring and dot
                p.style = Paint.Style.STROKE; p.strokeWidth = u * 0.09f; p.strokeCap = Paint.Cap.ROUND
                val a = u * .3f; val l = u * .14f; val rr = u * .08f
                for (sx in intArrayOf(-1, 1)) for (sy in intArrayOf(-1, 1)) {
                    c.drawPath(Path().apply {
                        moveTo(cx + sx * a, cy + sy * (a - l)); lineTo(cx + sx * a, cy + sy * (a - rr))
                        quadTo(cx + sx * a, cy + sy * a, cx + sx * (a - rr), cy + sy * a); lineTo(cx + sx * (a - l), cy + sy * a)
                    }, p)
                }
                c.drawCircle(cx, cy, u * .12f, p)
                p.style = Paint.Style.FILL
                c.drawCircle(cx, cy, u * .035f, p)
            }
            7 -> { // headphones: band + two ear cups
                p.style = Paint.Style.STROKE; p.strokeWidth = u * 0.085f; p.strokeCap = Paint.Cap.ROUND
                c.drawArc(cx - u * .3f, cy - u * .34f, cx + u * .3f, cy + u * .26f, 180f, 180f, false, p)
                p.style = Paint.Style.FILL
                c.drawRoundRect(cx - u * .38f, cy - u * .06f, cx - u * .22f, cy + u * .24f, u * .07f, u * .07f, p)
                c.drawRoundRect(cx + u * .22f, cy - u * .06f, cx + u * .38f, cy + u * .24f, u * .07f, u * .07f, p)
            }
            8 -> { // search magnifier
                p.style = Paint.Style.STROKE; p.strokeWidth = u * 0.09f; p.strokeCap = Paint.Cap.ROUND
                c.drawCircle(cx - u * .06f, cy - u * .06f, u * .2f, p)
                c.drawLine(cx + u * .09f, cy + u * .09f, cx + u * .27f, cy + u * .27f, p)
            }
            else -> { // G: ring open at the upper right + crossbar
                val w = u * 0.11f; val rad = u * .34f
                p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeCap = Paint.Cap.BUTT
                c.drawArc(cx - rad, cy - rad, cx + rad, cy + rad, 0f, 320f, false, p)
                c.drawLine(cx, cy, cx + rad + w / 2, cy, p)
                p.strokeCap = Paint.Cap.ROUND
            }
        }
    }
}
