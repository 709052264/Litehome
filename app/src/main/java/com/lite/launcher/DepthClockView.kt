package com.lite.launcher

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Wallpaper + clock. Long-press reports whether the press landed on the clock. */
class DepthClockView(c: Context) : View(c) {
    var topInset = 0
        set(v) { field = v; invalidate() }
    var onHold: ((Boolean) -> Unit)? = null
    var onTap: ((Int) -> Unit)? = null // 0 = the time, 1 = the date
    var onDoubleTap: (() -> Unit)? = null // two quick taps on empty space
    /** 0..1: fades the clock and date in (used by the reveal animation). The wallpaper is not affected. */
    var digitAlpha = 1f
        set(v) { field = v; invalidate() }
    /** false: only the wallpaper is drawn, the home screen shows its own clock instead (or none). */
    var showDigits = true
        set(v) { field = v; if (!v) { clockRect.setEmpty(); timeRect.setEmpty(); dateRect.setEmpty() }; invalidate() }
    var alarmDrag = false // drag the hours or minutes up/down to set an alarm
    var onAlarm: ((Int, Int) -> Unit)? = null
    private var armed = false
    private var picking = false
    private var pickHours = true
    private var baseH = 0
    private var baseM = 0
    private var curH = 0
    private var curM = 0
    private var pickStartY = 0f
    private var stacked = true
    private var splitX = 0f
    private var splitY = 0f
    private var style = 0 // 0 stacked, 1 inline 11:56, 2 joined 1156
    private var scale = 1f
    private var h24 = true
    private var dateFmt = "d MMM  EEE"
    private var ox = 0.5f // anchor x as a fraction of the width
    private var oy = 0.32f // anchor y as a fraction of the height
    private val clock = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(225, 255, 255, 255) }
    private val date = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 255, 255, 255) }
    private val clockRect = RectF()
    private val ink = Rect()

    // How far each glyph's real ink sits from the middle of its font box, measured by drawing it small, so it
    // does not depend on how getTextBounds treats the horizontal squeeze. Cached per font and squeeze.
    private val shiftCache = HashMap<String, FloatArray>()
    private var shiftFace: Typeface? = null
    private var shiftSx = -1f

    // formatters, the text for the current minute and the font measurements are cached: a redraw only draws
    private val fH24 = SimpleDateFormat("HH", Locale.US)
    private val fH12 = SimpleDateFormat("hh", Locale.US)
    private val fMin = SimpleDateFormat("mm", Locale.US)
    private var dateSdf: SimpleDateFormat? = null
    private var dateSdfPattern = ""
    private val nowDate = Date()
    private var cfgGen = 0
    private var cacheGen = -1
    private var cacheMinute = -1L
    private var cHH = ""
    private var cMM = ""
    private var cDate = ""
    private class Met(var face: Typeface? = null, var size: Float = -1f, var sx: Float = -1f, var cell: Float = 0f, var cap: Float = 0f, var colon: Float = 0f)
    private val mets = Array(4) { Met() }
    private var metNext = 0
    private fun met(): Met {
        for (m in mets) if (m.face === clock.typeface && m.size == clock.textSize && m.sx == clock.textScaleX) return m
        val m = mets[metNext]; metNext = (metNext + 1) % mets.size
        m.face = clock.typeface; m.size = clock.textSize; m.sx = clock.textScaleX
        var c = 0f; for (ch in '0'..'9') c = maxOf(c, clock.measureText(ch.toString()))
        m.cell = c
        clock.getTextBounds("1", 0, 1, ink); m.cap = ink.height().toFloat()
        m.colon = clock.measureText(":")
        return m
    }
    private fun inkMetrics(t: String): FloatArray { // [shift, half the ink width], both at the current text size
        if (clock.typeface !== shiftFace || clock.textScaleX != shiftSx) { shiftCache.clear(); shiftFace = clock.typeface; shiftSx = clock.textScaleX }
        val unit = shiftCache.getOrPut(t) {
            val p = Paint(clock).apply { textSize = 100f; textAlign = Paint.Align.LEFT; color = Color.WHITE }
            val adv = p.measureText(t)
            val bw = (adv + 80f).toInt().coerceAtLeast(60)
            val bm = Bitmap.createBitmap(bw, 200, Bitmap.Config.ALPHA_8)
            Canvas(bm).drawText(t, 40f, 140f, p)
            val px = IntArray(bw * 200); bm.getPixels(px, 0, bw, 0, 0, bw, 200); bm.recycle()
            var l = bw; var r = -1
            for (x in 0 until bw) for (y in 0 until 200) if ((px[y * bw + x] ushr 24) > 40) { if (x < l) l = x; if (x > r) r = x }
            if (r < 0) floatArrayOf(0f, 0f) else floatArrayOf(((l + r + 1) / 2f - 40f) - adv / 2f, (r + 1 - l) / 2f)
        }
        val k = clock.textSize / 100f
        return floatArrayOf(unit[0] * k, unit[1] * k)
    }
    private fun inkShift(t: String) = inkMetrics(t)[0]
    private fun inkHalf(t: String) = inkMetrics(t)[1]
    private fun capHeight(): Float = met().cap
    private val dateRect = RectF()
    private val timeRect = RectF()
    private val slop = ViewConfiguration.get(c).scaledTouchSlop
    private var downT = 0L
    private var held = false
    private var lastTapT = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var dx = 0f
    private var dy = 0f

    init { setOnLongClickListener { held = true; onHold?.invoke(clockRect.contains(dx, dy)); true } }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dx = e.x; dy = e.y; downT = e.eventTime; held = false; picking = false
                armed = alarmDrag && timeRect.contains(e.x, e.y)
            }
            MotionEvent.ACTION_MOVE -> {
                if (armed && !picking && e.pointerCount == 1) {
                    val ddx = e.x - dx; val ddy = e.y - dy
                    if (abs(ddy) > slop * 2 && abs(ddy) > abs(ddx) * 1.5f) startPick(e)
                }
                if (picking) { pickMove(e); return true }
            }
            MotionEvent.ACTION_UP -> {
                if (picking) { finishPick(true); return true }
                if (!held && e.eventTime - downT < 350 && abs(e.x - dx) < slop && abs(e.y - dy) < slop) tapped(e.x, e.y)
            }
            MotionEvent.ACTION_CANCEL -> { if (picking) { finishPick(false); return true } }
        }
        return super.onTouchEvent(e)
    }

    private fun startPick(e: MotionEvent) {
        picking = true; held = true; cancelLongPress()
        parent?.requestDisallowInterceptTouchEvent(true)
        val c = MotionEvent.obtain(e); c.action = MotionEvent.ACTION_CANCEL; super.onTouchEvent(c); c.recycle()
        val cal = java.util.Calendar.getInstance()
        val t0 = ((cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE) + 4) / 5) * 5 // next 5-minute mark
        baseH = (t0 / 60) % 24; baseM = t0 % 60; curH = baseH; curM = baseM
        pickHours = if (stacked) dy < splitY else dx < splitX
        pickStartY = e.y
        invalidate()
    }

    private fun pickMove(e: MotionEvent) {
        val step = (if (pickHours) 30 else 22) * resources.displayMetrics.density
        val steps = ((pickStartY - e.y) / step).toInt() // dragging up = later
        val nh = if (pickHours) Math.floorMod(baseH + steps, 24) else baseH
        val nm = if (pickHours) baseM else Math.floorMod(baseM / 5 + steps, 12) * 5
        if (nh != curH || nm != curM) { curH = nh; curM = nm; invalidate() }
    }

    private fun finishPick(commit: Boolean) {
        picking = false; invalidate()
        if (commit && (curH != baseH || curM != baseM)) onAlarm?.invoke(curH, curM)
    }

    /** Where the clock and date are, as last drawn (view coordinates). */
    fun clockArea(): RectF = RectF(clockRect)

    private fun tapped(x: Float, y: Float) {
        if (!dateRect.isEmpty && dateRect.contains(x, y)) { lastTapT = 0L; onTap?.invoke(1); return }
        if (timeRect.contains(x, y)) { lastTapT = 0L; onTap?.invoke(0); return }
        if (clockRect.contains(x, y)) return
        val t = System.currentTimeMillis()
        val near = 90 * resources.displayMetrics.density
        if (t - lastTapT < 320 && abs(x - lastTapX) < near && abs(y - lastTapY) < near) { lastTapT = 0L; onDoubleTap?.invoke() }
        else { lastTapT = t; lastTapX = x; lastTapY = y }
    }

    fun config(style: Int, scale: Float, h24: Boolean, dateFmt: String, face: Typeface, ox: Float, oy: Float) {
        this.style = style; this.scale = scale; this.h24 = h24; this.dateFmt = dateFmt; this.ox = ox; this.oy = oy
        cfgGen++
        clock.typeface = face
        invalidate()
    }

    override fun onDraw(cv: Canvas) {
        cv.drawColor(Color.argb(70, 0, 0, 0)) // a slight darkening over the system wallpaper keeps the text readable
        if (!showDigits) return
        val w = width.toFloat(); val h = height.toFloat()
        val layer = if (digitAlpha < 1f) cv.saveLayerAlpha(0f, 0f, w, h, (255 * digitAlpha).toInt().coerceIn(0, 255)) else -1
        val hh: String; val mm: String; val dateStr: String
        if (picking) {
            hh = String.format(Locale.US, "%02d", if (h24) curH else (if (curH % 12 == 0) 12 else curH % 12)); mm = String.format(Locale.US, "%02d", curM); dateStr = ""
        } else {
            val nowMs = System.currentTimeMillis()
            val minute = nowMs / 60000L
            if (minute != cacheMinute || cfgGen != cacheGen) { // text only changes once a minute
                cacheMinute = minute; cacheGen = cfgGen; nowDate.time = nowMs
                cHH = (if (h24) fH24 else fH12).format(nowDate); cMM = fMin.format(nowDate)
                cDate = if (dateFmt.isNotEmpty()) {
                    if (dateSdf == null || dateSdfPattern != dateFmt) { dateSdf = SimpleDateFormat(dateFmt, Locale.getDefault()); dateSdfPattern = dateFmt }
                    dateSdf!!.format(nowDate)
                } else ""
            }
            hh = cHH; mm = cMM; dateStr = cDate
        }
        val cx = w * ox            // anchor: the middle of the clock, so 50% really is centered
        val cy = h * oy
        val pad = 16 * resources.displayMetrics.density
        date.textSize = h * 0.024f
        date.textAlign = Paint.Align.CENTER
        clock.textScaleX = 1f
        val top: Float; val bottom: Float; val half: Float
        fun digitCell(): Float = met().cell
        fun put(s: String, firstCenter: Float, cell: Float, base: Float) { // every digit sits centred in an equal-width cell
            clock.textAlign = Paint.Align.CENTER
            for ((i, ch) in s.withIndex()) {
                val t = ch.toString()
                // centring uses the font box, so a thin digit like 1 sat off to one side: shift so the ink itself is centred
                cv.drawText(t, firstCenter + i * cell - inkShift(t), base, clock)
            }
        }
        if (style == 0) {
            clock.textSize = h * 0.2f * scale
            val cell = digitCell()
            val d = capHeight(); val gap = h * 0.03f
            val blockH = 2 * d + gap
            top = cy - blockH / 2
            put(hh, cx - cell / 2, cell, top + d)
            put(mm, cx - cell / 2, cell, top + 2 * d + gap)
            half = cell; bottom = top + blockH
            stacked = true; splitY = top + d + gap / 2
        } else {
            clock.textSize = h * 0.34f * scale
            val target = w * 0.86f * scale
            val cell1 = digitCell(); val colon1 = met().colon
            clock.textScaleX = target / (if (style == 1) 4 * cell1 + colon1 else 4 * cell1)
            val cell = digitCell(); val cw = met().colon
            val capH = capHeight()
            top = cy - capH / 2
            val base = top + capH
            // the cells are a fixed grid, but the ink of the two end digits differs (a thin 1 vs a wide 7), so slide the whole
            // block until the left and right ends are cut off (or spaced) equally
            val dx = (inkHalf(hh.first().toString()) - inkHalf(mm.last().toString())) / 2f
            if (style == 1) {
                put(hh, cx + dx - cw / 2 - 1.5f * cell, cell, base)
                clock.textAlign = Paint.Align.CENTER; cv.drawText(":", cx + dx - inkShift(":"), base, clock)
                put(mm, cx + dx + cw / 2 + 0.5f * cell, cell, base)
            } else {
                put(hh, cx + dx - 1.5f * cell, cell, base)
                put(mm, cx + dx + 0.5f * cell, cell, base)
            }
            half = target / 2; bottom = base
            stacked = false; splitX = cx + dx
        }
        val dateY = top - h * 0.035f
        val dateText = if (picking) "Alarm" + (if (h24) "" else if (curH < 12) "  AM" else "  PM")
            else dateStr
        if (dateText.isNotEmpty()) cv.drawText(dateText, cx, dateY, date)
        clockRect.set(cx - half - pad, dateY - date.textSize - pad, cx + half + pad, bottom + pad)
        timeRect.set(cx - half - pad, top - pad, cx + half + pad, bottom + pad)
        if (dateText.isNotEmpty()) {
            val tw = date.measureText(dateText)
            dateRect.set(cx - tw / 2 - pad, dateY - date.textSize - pad / 2, cx + tw / 2 + pad, dateY + pad / 2)
        } else dateRect.setEmpty()
        if (layer >= 0) cv.restoreToCount(layer)
    }
}
