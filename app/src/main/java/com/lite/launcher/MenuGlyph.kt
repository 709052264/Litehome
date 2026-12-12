package com.lite.launcher

import android.content.Context
import android.graphics.*
import android.view.View

/** Plain line glyphs for the home menu: just the symbol in the icon tint, no plate. All drawn on a 24 x 24 grid. */
class MenuGlyph(c: Context, private val kind: Int, tint: Int = Color.WHITE) : View(c) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = tint }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = tint }
    private val path = Path()

    override fun onDraw(cv: Canvas) {
        val u = minOf(width, height) / 24f
        cv.save()
        cv.translate((width - 24f * u) / 2f, (height - 24f * u) / 2f)
        cv.scale(u, u)
        line.strokeWidth = 1.9f
        path.reset()
        when (kind) {
            0 -> { // wallpaper: frame, sun, hills
                cv.drawRoundRect(RectF(3f, 4f, 21f, 20f), 3f, 3f, line)
                cv.drawCircle(9f, 9.5f, 1.7f, fill)
                path.moveTo(3.5f, 17f); path.lineTo(9f, 12.5f); path.lineTo(13f, 16f); path.lineTo(16f, 13.2f); path.lineTo(20.5f, 17.5f)
                cv.drawPath(path, line)
            }
            1 -> { // home
                path.moveTo(3.5f, 11.5f); path.lineTo(12f, 4f); path.lineTo(20.5f, 11.5f)
                path.moveTo(6f, 10f); path.lineTo(6f, 20f); path.lineTo(18f, 20f); path.lineTo(18f, 10f)
                path.moveTo(10f, 20f); path.lineTo(10f, 14.5f); path.lineTo(14f, 14.5f); path.lineTo(14f, 20f)
                cv.drawPath(path, line)
            }
            2 -> { // icon style: squircle with a spark
                cv.drawRoundRect(RectF(3.5f, 3.5f, 20.5f, 20.5f), 7f, 7f, line)
                path.moveTo(12f, 7.5f); path.quadTo(12f, 12f, 16.5f, 12f); path.quadTo(12f, 12f, 12f, 16.5f); path.quadTo(12f, 12f, 7.5f, 12f); path.quadTo(12f, 12f, 12f, 7.5f)
                cv.drawPath(path, line)
            }
            3 -> { // dock: a bar with three dots, two icons above
                cv.drawRoundRect(RectF(3f, 14f, 21f, 20.5f), 3.5f, 3.5f, line)
                cv.drawCircle(8f, 17.25f, 1f, fill); cv.drawCircle(12f, 17.25f, 1f, fill); cv.drawCircle(16f, 17.25f, 1f, fill)
                cv.drawRoundRect(RectF(5f, 4f, 10.5f, 9.5f), 2f, 2f, line)
                cv.drawRoundRect(RectF(13.5f, 4f, 19f, 9.5f), 2f, 2f, line)
            }
            4 -> { // search
                cv.drawCircle(10.5f, 10.5f, 6f, line)
                cv.drawLine(15f, 15f, 20.5f, 20.5f, line)
            }
            5 -> { // letter with a shadow
                val sh = Paint(line).apply { alpha = 90 }
                cv.save(); cv.translate(1.8f, 1.8f)
                path.moveTo(5f, 18.5f); path.lineTo(11f, 4.5f); path.lineTo(17f, 18.5f); path.moveTo(7.3f, 13.5f); path.lineTo(14.7f, 13.5f)
                cv.drawPath(path, sh); cv.restore()
                cv.drawPath(path, line)
            }
            6 -> { // two sliders
                cv.drawLine(3.5f, 8f, 20.5f, 8f, line); cv.drawLine(3.5f, 16f, 20.5f, 16f, line)
                cv.drawCircle(9f, 8f, 2.6f, fill); cv.drawCircle(15.5f, 16f, 2.6f, fill)
            }
            7 -> { // eye with a slash
                path.moveTo(2.5f, 12f); path.quadTo(12f, 3.5f, 21.5f, 12f); path.quadTo(12f, 20.5f, 2.5f, 12f)
                cv.drawPath(path, line)
                cv.drawCircle(12f, 12f, 2.6f, line)
                cv.drawLine(4.5f, 4.5f, 19.5f, 19.5f, line)
            }
            8 -> { // padlock
                cv.drawRoundRect(RectF(5f, 11f, 19f, 21f), 2.8f, 2.8f, line)
                path.moveTo(8f, 11f); path.lineTo(8f, 8f); path.arcTo(RectF(8f, 4f, 16f, 12f), 180f, 180f); path.lineTo(16f, 11f)
                cv.drawPath(path, line)
                cv.drawCircle(12f, 15.2f, 1.3f, fill)
            }
            9 -> { // backup: tray with a down arrow
                path.moveTo(4f, 14f); path.lineTo(4f, 18.5f); path.quadTo(4f, 20f, 5.5f, 20f); path.lineTo(18.5f, 20f); path.quadTo(20f, 20f, 20f, 18.5f); path.lineTo(20f, 14f)
                path.moveTo(12f, 4f); path.lineTo(12f, 15f)
                path.moveTo(7.8f, 11f); path.lineTo(12f, 15.2f); path.lineTo(16.2f, 11f)
                cv.drawPath(path, line)
            }
            10 -> { // bolt
                path.moveTo(13.5f, 3f); path.lineTo(6f, 13.5f); path.lineTo(11.5f, 13.5f); path.lineTo(10.5f, 21f); path.lineTo(18f, 10f); path.lineTo(12.5f, 10f); path.close()
                cv.drawPath(path, line)
            }
            15 -> { // update: arrow up out of a tray
                path.moveTo(4f, 15f); path.lineTo(4f, 19f); path.quadTo(4f, 20.5f, 5.5f, 20.5f); path.lineTo(18.5f, 20.5f); path.quadTo(20f, 20.5f, 20f, 19f); path.lineTo(20f, 15f)
                path.moveTo(12f, 15.5f); path.lineTo(12f, 3.8f)
                path.moveTo(7.6f, 8.2f); path.lineTo(12f, 3.8f); path.lineTo(16.4f, 8.2f)
                cv.drawPath(path, line)
            }
            14 -> { // info
                cv.drawCircle(12f, 12f, 9f, line)
                cv.drawCircle(12f, 7.6f, 1.2f, fill)
                cv.drawLine(12f, 11f, 12f, 16.8f, line)
            }
            13 -> { // ripple
                val p2 = Paint(line)
                cv.drawCircle(12f, 12f, 2.2f, fill)
                p2.alpha = 200; cv.drawCircle(12f, 12f, 6f, p2)
                p2.alpha = 110; cv.drawCircle(12f, 12f, 9.8f, p2)
            }
            12 -> { // gear
                cv.drawCircle(12f, 12f, 3.2f, line); cv.drawCircle(12f, 12f, 7f, line)
                for (k in 0 until 8) {
                    val a = Math.toRadians(k * 45.0); val cs = Math.cos(a).toFloat(); val sn = Math.sin(a).toFloat()
                    cv.drawLine(12f + cs * 7f, 12f + sn * 7f, 12f + cs * 10f, 12f + sn * 10f, line)
                }
            }
            11 -> { // swap arrows (rearrange)
                path.moveTo(4.5f, 8f); path.lineTo(19.5f, 8f); path.moveTo(15.8f, 4.3f); path.lineTo(19.5f, 8f); path.lineTo(15.8f, 11.7f)
                path.moveTo(19.5f, 16f); path.lineTo(4.5f, 16f); path.moveTo(8.2f, 12.3f); path.lineTo(4.5f, 16f); path.lineTo(8.2f, 19.7f)
                cv.drawPath(path, line)
            }
        }
        cv.restore()
    }
}
