package com.lite.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** A thin bright edge around the whole screen, brightest at the top left, with a faint sheen over the top half: the rim of the drawer's glass. */
class FrostEdge(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val rect = RectF()
    private val path = Path()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val inset = 3f * d
        rect.set(inset, inset, w - inset, h - inset)
        path.reset()
        path.addRoundRect(rect, 40f * d, 40f * d, Path.Direction.CW)
    }

    override fun onDraw(c: Canvas) {
        if (rect.isEmpty) return
        Glass.overlay(c, path, rect, 1.8f * d, 170, 22)
    }
}
