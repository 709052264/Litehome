#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Lite Home patch: round badges that hang over the icon + a Home layout window you can scroll and fit  (run AFTER patch_badges.py)

Run it from the repo root (the folder that contains `app/`):

    python3 patch_badge_round.py

1. Badges: a round badge (like Lawnchair / stock Android) hangs over the icon's top right corner, about a quarter of it outside
   the icon. Counts up to 99 are a circle; "99+" is a slightly wider pill. This replaces BadgeIconView.kt, so patch_badge_size.py
   (bigger badge) is not needed any more; the size is the one from that patch.
2. Home layout > Layout: the rulers could not be scrolled over. A ruler grabbed every touch at once, so a drag up or down on
   a ruler never scrolled the list, and the settings below could not be reached. Now a ruler only takes a sideways drag (or a tap);
   an up / down drag scrolls the list. (This is in RulerView.kt, so every window with rulers scrolls this way.)
3. The rulers in Home layout are shorter (84 dp instead of 108 dp), so more of them fit and they sit closer together.

Safe to run twice. If an anchor is not found it stops BEFORE writing anything.
"""
import pathlib
import sys

ROOT = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(".")
PKG = ROOT / "app/src/main/java/com/lite/launcher"


def locate(name):
    p = PKG / name
    if p.exists():
        return p
    hits = [h for h in ROOT.rglob(name) if "launcher" in str(h)]
    if not hits:
        sys.exit(f"ERROR: {name} not found under {ROOT.resolve()} - run this from the repo root.")
    return hits[0]


def read(p):
    raw = p.read_bytes().decode("utf-8")
    return raw.replace("\r\n", "\n"), "\r\n" in raw


def write(p, text, crlf):
    if crlf:
        text = text.replace("\n", "\r\n")
    p.write_bytes(text.encode("utf-8"))


def sub(text, old, new, label):
    if old in new:
        if new in text:
            print(f"  = {label}: already applied")
            return text
    elif old not in text and new in text:
        print(f"  = {label}: already applied")
        return text
    n = text.count(old)
    if n == 1:
        print(f"  + {label}")
        return text.replace(old, new)
    sys.exit(f"ERROR: {label}: expected exactly 1 match, found {n}. Nothing was written.")


BADGE_KT = r'''package com.lite.launcher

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
'''


def main():
    # ---- BadgeIconView.kt ------------------------------------------------------------------
    bp = locate("BadgeIconView.kt")
    btext, bcrlf = read(bp)
    badge_new = None
    if "onAttachedToWindow" in btext:
        print("BadgeIconView.kt: already patched")
    elif "class BadgeIconView" not in btext:
        sys.exit("ERROR: run patch_badges.py first. Nothing was written.")
    else:
        print("BadgeIconView.kt: rewriting")
        badge_new = BADGE_KT

    # ---- RulerView.kt ----------------------------------------------------------------------
    rp = locate("RulerView.kt")
    r, rcrlf = read(rp)
    print("RulerView.kt:")
    r = sub(r, "import android.view.View\n", "import android.view.View\nimport android.view.ViewConfiguration\n", "import ViewConfiguration")
    r = sub(r,
            "    private var dragging = false\n    private var lift = 0f\n",
            "    private var dragging = false\n    private var lift = 0f\n"
            "\n"
            "    /** A shorter ruler (84 dp instead of 108 dp) for windows with many of them. */\n"
            "    var compact = false\n"
            "    private var downX = 0f\n"
            "    private var downY = 0f\n"
            "    private var horizontal = false\n"
            "    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop\n",
            "compact + touch state")
    r = sub(r,
            "    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(MeasureSpec.getSize(w), (108 * d).toInt()) }\n",
            "    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(MeasureSpec.getSize(w), ((if (compact) 84f else 108f) * d).toInt()) }\n",
            "compact height")
    r = sub(r,
            '''    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { dragging = true; parent?.requestDisallowInterceptTouchEvent(true); setFrom(e.x); postInvalidateOnAnimation() }
            MotionEvent.ACTION_MOVE -> if (dragging) setFrom(e.x)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { dragging = false; postInvalidateOnAnimation() }
        }
        return true
    }
''',
            '''    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            // the ticks lift at once; the value waits for a sideways drag or a tap, so a list around the ruler can still scroll up and down
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; horizontal = false; dragging = true; postInvalidateOnAnimation() }
            MotionEvent.ACTION_MOVE -> {
                if (!horizontal && abs(e.x - downX) > slop && abs(e.x - downX) > abs(e.y - downY)) {
                    horizontal = true
                    parent?.requestDisallowInterceptTouchEvent(true) // from here on it is a drag along the ruler
                }
                if (horizontal) setFrom(e.x)
            }
            MotionEvent.ACTION_UP -> {
                if (!horizontal && abs(e.x - downX) <= slop && abs(e.y - downY) <= slop) setFrom(e.x) // a tap sets the value
                dragging = false; postInvalidateOnAnimation()
            }
            MotionEvent.ACTION_CANCEL -> { dragging = false; postInvalidateOnAnimation() }
        }
        return true
    }
''', "ruler: scrolling over it works")
    r = sub(r, "        val baseY = height - 12f * d\n", "        val baseY = height - (if (compact) 11f else 12f) * d\n", "compact: baseline")
    r = sub(r, "            val h = (base + lift * 22f * f) * d\n", "            val h = (base + lift * (if (compact) 16f else 22f) * f) * d\n", "compact: lift")
    r = sub(r, "            val by = 36f * d\n            val r = 17f * d * (0.6f + 0.4f * lift)\n",
            "            val by = (if (compact) 22f else 36f) * d\n            val r = (if (compact) 14f else 17f) * d * (0.6f + 0.4f * lift)\n", "compact: bubble")
    r = sub(r, "            dark.textSize = 14f * d * (0.6f + 0.4f * lift)\n", "            dark.textSize = (if (compact) 13f else 14f) * d * (0.6f + 0.4f * lift)\n", "compact: bubble text")

    # ---- MainActivity.kt: Home layout rulers are compact -------------------------------------
    mp = locate("MainActivity.kt")
    m, mcrlf = read(mp)
    print("MainActivity.kt:")
    m = sub(m,
            "            this.title = title; value = prefs.getInt(key, def)\n            onChange = { v -> prefs.edit().putInt(key, v).apply(); renderHomeList() }\n",
            "            this.title = title; value = prefs.getInt(key, def)\n            compact = true // closer together, so more of them fit\n"
            "            onChange = { v -> prefs.edit().putInt(key, v).apply(); renderHomeList() }\n",
            "Home layout rulers: compact")

    # everything was checked; only now write
    if badge_new is not None:
        write(bp, badge_new, bcrlf)
    write(rp, r, rcrlf)
    write(mp, m, mcrlf)
    print("\nDone. Check with `git diff`, then commit and run the Build APK action.")


if __name__ == "__main__":
    main()
