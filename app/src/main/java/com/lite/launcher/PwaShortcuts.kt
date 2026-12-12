package com.lite.launcher

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Process

/**
 * Web apps (and any other shortcut) that were pinned to Lite Home with "Add to home screen".
 * In the drawer each one is an entry whose key starts with "shortcut:" instead of a package name.
 */
object PwaShortcuts {
    private const val PREFIX = "shortcut:"
    private const val S = 192 // same master size as the app icons
    private val found = HashMap<String, ShortcutInfo>()
    private val bitmaps = HashMap<String, Bitmap>()
    private var bitmapStyle = ""

    fun isKey(k: String) = k.startsWith(PREFIX)

    fun keyOf(si: ShortcutInfo): String = PREFIX + si.getPackage() + "/" + si.id

    fun labelOf(si: ShortcutInfo): String =
        si.shortLabel?.toString()?.takeIf { it.isNotBlank() } ?: si.longLabel?.toString()?.takeIf { it.isNotBlank() } ?: si.id

    /** Every shortcut pinned to Lite Home. Empty unless Lite Home is the default launcher. */
    fun list(ctx: Context): List<ShortcutInfo> {
        val la = ctx.getSystemService(LauncherApps::class.java) ?: return emptyList()
        return try {
            if (!la.hasShortcutHostPermission()) emptyList<ShortcutInfo>()
            else {
                val q = LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                val l = la.getShortcuts(q, Process.myUserHandle()).orEmpty().filter { it.isEnabled }
                found.clear(); l.forEach { found[keyOf(it)] = it }
                l
            }
        } catch (_: Exception) { emptyList() }
    }

    fun start(ctx: Context, k: String): Boolean {
        val la = ctx.getSystemService(LauncherApps::class.java) ?: return false
        val si = found[k] ?: list(ctx).firstOrNull { keyOf(it) == k } ?: return false
        return try { la.startShortcut(si, null, null); true } catch (_: Exception) { false }
    }

    /** Takes the shortcut off Lite Home (the web app itself stays in the browser). */
    fun unpin(ctx: Context, k: String) {
        val la = ctx.getSystemService(LauncherApps::class.java) ?: return
        val all = list(ctx)
        val si = all.firstOrNull { keyOf(it) == k } ?: return
        val pkg = si.getPackage()
        val keep = all.filter { it.getPackage() == pkg && it.id != si.id }.map { it.id }
        try { la.pinShortcuts(pkg, keep, Process.myUserHandle()) } catch (_: Exception) {}
        bitmaps.remove(k)
    }

    /** Icon in the same plate and shape as the app icons (the web app's own picture, in colour). Call from the main thread. */
    fun icon(ctx: Context, k: String): Bitmap {
        val p = ctx.applicationContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val shape = p.getInt("iconShape", 1)
        val plate = 0 // fixed: black plate
        val style = "$shape-$plate-1-${IconTheme.load(p).source}" // cream logo; the source follows light / dark mode when set to follow the system
        if (style != bitmapStyle) { bitmaps.clear(); bitmapStyle = style }
        bitmaps[k]?.let { return it }
        val si = found[k]
        val b = render(ctx, si, shape, plate)
        if (si != null) bitmaps[k] = b // a placeholder is not kept, so the real icon replaces it
        return b
    }

    private fun render(ctx: Context, si: ShortcutInfo?, shape: Int, plate: Int): Bitmap {
        val top = when (plate) { 1 -> 0xFF3A3A3F.toInt(); 2 -> 0xFF1B2236.toInt(); else -> 0xFF2A2A2D.toInt() }
        val bottom = when (plate) { 1 -> 0xFF1C1C1F.toInt(); 2 -> 0xFF080B14.toInt(); else -> 0xFF0B0B0C.toInt() }
        val s = S.toFloat()
        val bmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = RectF(s * 0.07f, s * 0.05f, s * 0.93f, s * 0.93f)
        val rad = when (shape) { 0 -> r.width() / 2; 1 -> r.width() * 0.36f; else -> r.width() * 0.2f }
        val path = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, r.top, 0f, r.bottom, top, bottom, Shader.TileMode.CLAMP)
            setShadowLayer(s * 0.06f, 0f, s * 0.03f, 0x80000000.toInt())
        })
        c.save(); c.clipPath(path)
        val icon: Drawable? = try {
            if (si == null) null
            else ctx.getSystemService(LauncherApps::class.java)?.getShortcutIconDrawable(si, ctx.resources.displayMetrics.densityDpi)
        } catch (_: Exception) { null }
        if (icon != null) { if (!drawGlyph(ctx, c, icon, r)) drawOriginal(c, icon, r) } else drawLetter(c, if (si != null) labelOf(si) else "?", s)
        c.restore()
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = s * 0.012f; color = 0x33FFFFFF })
        return bmp
    }

    /**
     * The web app's picture as a one-colour logo in the theme's logo colour, like the other icons (Lite Home look only).
     * Returns false when no clear logo can be found; then the picture is drawn as it is.
     */
    private fun drawGlyph(ctx: Context, c: Canvas, icon: Drawable, r: RectF): Boolean {
        try {
            val th = IconTheme.load(ctx.applicationContext.getSharedPreferences("home", Context.MODE_PRIVATE))
            if (th.source != 0) return false
            val n = 128
            val src = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val sc = Canvas(src)
            if (icon is AdaptiveIconDrawable) {
                val m = n / 2; val b = (n * 0.75f).toInt()
                icon.background?.let { it.setBounds(m - b, m - b, m + b, m + b); it.draw(sc) }
                icon.foreground?.let { it.setBounds(m - b, m - b, m + b, m + b); it.draw(sc) }
            } else { icon.setBounds(0, 0, n, n); icon.draw(sc) }
            val px = IntArray(n * n)
            src.getPixels(px, 0, n, 0, 0, n, n)
            // the background colour is what the opaque pixels along the border agree on
            val rs = ArrayList<Int>(); val gs = ArrayList<Int>(); val bs = ArrayList<Int>()
            for (i in 0 until n) for (j in 0 until n) {
                if (i > 2 && j > 2 && i < n - 3 && j < n - 3) continue
                val p = px[i * n + j]
                if ((p ushr 24) < 200) continue
                rs.add((p shr 16) and 255); gs.add((p shr 8) and 255); bs.add(p and 255)
            }
            val bgOk = rs.size > 40
            var br = 0; var bg = 0; var bb = 0
            if (bgOk) { rs.sort(); gs.sort(); bs.sort(); br = rs[rs.size / 2]; bg = gs[gs.size / 2]; bb = bs[bs.size / 2] }
            // the logo is whatever differs clearly from the background (or, with no background, whatever is not transparent)
            val mask = FloatArray(n * n)
            var cover = 0
            for (i in px.indices) {
                val p = px[i]
                val a = (p ushr 24) / 255f
                val v = if (bgOk) {
                    val d = maxOf(kotlin.math.abs(((p shr 16) and 255) - br), kotlin.math.abs(((p shr 8) and 255) - bg), kotlin.math.abs((p and 255) - bb))
                    a * ((d - 28) / 70f).coerceIn(0f, 1f)
                } else a
                mask[i] = v
                if (v > 0.3f) cover++
            }
            val frac = cover / (n * n).toFloat()
            if (frac < 0.015f || frac > 0.6f) return false
            var x0 = n; var y0 = n; var x1 = -1; var y1 = -1
            for (y in 0 until n) for (x in 0 until n) if (mask[y * n + x] > 0.2f) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }
            if (x1 < x0 || y1 < y0) return false
            val bw = x1 - x0 + 1; val bh = y1 - y0 + 1
            val gp = IntArray(bw * bh)
            for (y in 0 until bh) for (x in 0 until bw) gp[y * bw + x] = ((mask[(y0 + y) * n + x0 + x] * 255).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
            val glyph = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            glyph.setPixels(gp, 0, bw, 0, 0, bw, bh)
            val k = th.logoPct / 100f * r.width() / maxOf(bw, bh)
            val cx = (r.left + r.right) / 2; val cy = (r.top + r.bottom) / 2
            val dst = RectF(cx - bw * k / 2, cy - bh * k / 2, cx + bw * k / 2, cy + bh * k / 2)
            c.drawBitmap(glyph, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(th.tintColor, PorterDuff.Mode.SRC_IN) })
            return true
        } catch (_: Exception) { return false }
    }

    private fun drawOriginal(c: Canvas, icon: Drawable, r: RectF) {
        val cx = (r.left + r.right) / 2; val cy = (r.top + r.bottom) / 2
        if (icon is AdaptiveIconDrawable) {
            val box = r.width() * 1.5f / 2
            val l = (cx - box).toInt(); val tp = (cy - box).toInt(); val rt = (cx + box).toInt(); val bt = (cy + box).toInt()
            icon.background?.let { it.setBounds(l, tp, rt, bt); it.draw(c) }
            icon.foreground?.let { it.setBounds(l, tp, rt, bt); it.draw(c) }
        } else {
            val box = r.width() * 0.84f / 2
            icon.setBounds((cx - box).toInt(), (cy - box).toInt(), (cx + box).toInt(), (cy + box).toInt())
            icon.draw(c)
        }
    }

    private fun drawLetter(c: Canvas, label: String, s: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = s * 0.4f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
        c.drawText(label.take(1).uppercase(), s / 2, s * 0.49f - (p.ascent() + p.descent()) / 2, p)
    }
}
