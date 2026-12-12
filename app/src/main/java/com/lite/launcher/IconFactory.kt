package com.lite.launcher

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.min

/**
 * One pipeline for every app: plate -> logo (cropped, same size, centered, tinted) -> shape clip -> glass edge.
 * Icons are saved to disk, keyed by theme + package + app version + overrides, and built in the background.
 */
object IconFactory {
    const val S = 192          // master icon size in px
    private const val W = 216  // work size for reading a logo
    private val lock = Any()
    private val mem = object : LruCache<String, Bitmap>(20 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount / 1024 }
    private val verCache = HashMap<String, Long>()
    private val gen = AtomicInteger()
    private val pool = Executors.newFixedThreadPool(2)
    private val ui = Handler(Looper.getMainLooper())

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("home", Context.MODE_PRIVATE)
    private fun meta(ctx: Context) = ctx.applicationContext.getSharedPreferences("iconmeta", Context.MODE_PRIVATE)
    private fun dir(ctx: Context) = File(ctx.applicationContext.filesDir, "iconcache").apply { mkdirs() }

    private fun ver(ctx: Context, pkg: String): Long = synchronized(verCache) {
        verCache.getOrPut(pkg) { try { ctx.packageManager.getPackageInfo(pkg, 0).longVersionCode } catch (_: Exception) { 0L } }
    }

    private fun keyOf(ctx: Context, p: android.content.SharedPreferences, t: IconTheme, pkg: String): String {
        val mode = p.getInt("im_$pkg", 0)
        val size = p.getInt("ils_$pkg", 100)
        val custom = if (mode == 3) File(ctx.applicationContext.filesDir, "icon_$pkg.png").lastModified() else 0L
        return "${t.key()}_${pkg}_${ver(ctx, pkg)}_m${mode}_z${size}_c$custom".replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    // ---------- public ----------
    /** The themed icon for this app: memory, then disk, then built on the spot. */
    fun get(ctx: Context, pkg: String): Bitmap {
        val p = prefs(ctx)
        val key = keyOf(ctx, p, IconTheme.load(p), pkg)
        mem.get(key)?.let { return it }
        synchronized(lock) {
            mem.get(key)?.let { return it }
            val f = File(dir(ctx), "$key.png")
            if (f.exists() && meta(ctx).contains(key)) {
                BitmapFactory.decodeFile(f.path)?.let { mem.put(key, it); return it }
            }
            val (b, review) = build(ctx.applicationContext, p, IconTheme.load(p), pkg)
            save(ctx, key, b, review)
            mem.put(key, b)
            return b
        }
    }

    /** Loads every icon into memory in the background, so lists can show them instantly. */
    fun warm(ctx: Context) {
        val app = ctx.applicationContext
        Thread { Thread.currentThread().priority = Thread.MIN_PRIORITY; for (pkg in launcherPkgs(app)) get(app, pkg) }.start()
    }

    /** Same as get, but off the main thread. */
    fun load(ctx: Context, pkg: String, cb: (Bitmap) -> Unit) {
        val app = ctx.applicationContext
        pool.execute { val b = get(app, pkg); ui.post { cb(b) } }
    }

    /** True when auto could not make a clean white logo for this app (a letter tile is shown instead). */
    fun needsReview(ctx: Context, pkg: String): Boolean {
        val p = prefs(ctx)
        return meta(ctx).getBoolean(keyOf(ctx, p, IconTheme.load(p), pkg), false)
    }

    /** Builds every missing icon in the background, then removes stale ones. A newer call cancels an older one. */
    fun prewarm(ctx: Context, delayMs: Long = 0, done: (() -> Unit)? = null) {
        val app = ctx.applicationContext
        val id = gen.incrementAndGet()
        Thread {
            Thread.currentThread().priority = Thread.MIN_PRIORITY
            if (delayMs > 0) try { Thread.sleep(delayMs) } catch (_: InterruptedException) {}
            if (id != gen.get()) return@Thread
            synchronized(verCache) { verCache.clear() }
            val p = prefs(app); val t = IconTheme.load(p); val m = meta(app)
            val keep = HashSet<String>()
            // following the system: keep the icons of the other mode too, so a day / night switch does not rebuild everything
            val alt = if (p.getInt("iconSource", 0) == 2) t.copy(source = if (t.source == 0) 1 else 0) else null
            for (pkg in launcherPkgs(app)) {
                if (id != gen.get()) return@Thread
                val key = keyOf(app, p, t, pkg)
                keep.add(key)
                if (alt != null) keep.add(keyOf(app, p, alt, pkg))
                synchronized(lock) {
                    if (!(File(dir(app), "$key.png").exists() && m.contains(key))) {
                        val (b, review) = build(app, p, t, pkg)
                        save(app, key, b, review)
                    }
                }
            }
            val ed = m.edit()
            m.all.keys.filter { it !in keep }.forEach { ed.remove(it) }
            ed.apply()
            dir(app).listFiles()?.forEach { if (it.name.removeSuffix(".png") !in keep) it.delete() }
            ui.post { done?.invoke() }
        }.start()
    }

    private fun launcherPkgs(ctx: Context): List<String> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return ctx.packageManager.queryIntentActivities(i, 0).map { it.activityInfo.packageName }.filter { it != ctx.packageName }.distinct()
    }

    private fun save(ctx: Context, key: String, b: Bitmap, review: Boolean) {
        try { File(dir(ctx), "$key.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (_: Exception) {}
        meta(ctx).edit().putBoolean(key, review).apply()
    }

    // ---------- build ----------
    /** Returns the icon and whether auto failed (needs review). */
    private fun build(ctx: Context, p: android.content.SharedPreferences, t: IconTheme, pkg: String): Pair<Bitmap, Boolean> {
        val s = S.toFloat()
        val bmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = RectF(s * 0.07f, s * 0.05f, s * 0.93f, s * 0.93f)
        val rad = when (t.shape) { 0 -> r.width() / 2; 1 -> r.width() * 0.36f; else -> r.width() * 0.2f }
        val path = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, r.top, 0f, r.bottom, t.plateTop, t.plateBottom, Shader.TileMode.CLAMP)
            setShadowLayer(s * 0.06f, 0f, s * 0.03f, 0x80000000.toInt())
        })
        c.save(); c.clipPath(path)
        val review = try { content(ctx, c, t, pkg, r, s, p.getInt("im_$pkg", 0).let { if (it == 0 && t.source == 1) 1 else it }, p.getInt("ils_$pkg", 100) / 100f) } catch (_: Exception) { letter(ctx, c, t, pkg, s, 1f); true }
        c.restore()
        if (t.source != 1) Glass.overlay(c, path, r, s * 0.025f, t.rim, t.shine)
        return bmp to review
    }

    /** Draws the logo. Returns true if auto failed and a letter tile was used. */
    private fun content(ctx: Context, c: Canvas, t: IconTheme, pkg: String, r: RectF, s: Float, mode: Int, mult: Float): Boolean {
        val icon: Drawable? = try { ctx.packageManager.getApplicationIcon(pkg) } catch (_: Exception) { null }
        when (mode) {
            3 -> if (drawCustom(ctx, c, pkg, s, mult)) return false
            1 -> if (icon != null) { drawOriginal(c, icon, r, mult); return false }
            2 -> { letter(ctx, c, t, pkg, s, mult); return false }
            4 -> if (icon != null && autoLogo(c, t, icon, r, s, mult)) return false                    // Layer: the app's own logo layer, tinted
            5 -> if (icon != null && grayFallback(c, icon, r, mult)) return false                       // Grayscale (inverted if light)
            6 -> { val g = Lawn.glyph(ctx, pkg); if (g != null && drawMask(c, t, g, r, s, mult, false)) return false } // Stock glyph
        }
        if (icon == null) { letter(ctx, c, t, pkg, s, mult); return true }
        if (pkg.contains("camera", true)) { cameraGlyph(c, t, s, mult); return false } // its own logo is a solid blob
        if (!autoLogo(c, t, icon, r, s, mult)) {
            val g = Lawn.glyph(ctx, pkg)                       // 1. stock glyph from the bundled icon pack
            if (g != null && drawMask(c, t, g, r, s, mult, false)) return true
            if (!grayFallback(c, icon, r, mult)) letter(ctx, c, t, pkg, s, mult) // 2. grayscale / 3. letter
            return true // still listed under Needs review
        }
        return false
    }

    /** Auto: monochrome (or foreground) layer only -> crop to the visible shape -> same size -> centered -> tinted. */
    private fun autoLogo(c: Canvas, t: IconTheme, icon: Drawable, r: RectF, s: Float, mult: Float): Boolean {
        val src: Drawable? = if (icon is AdaptiveIconDrawable) {
            (if (Build.VERSION.SDK_INT >= 33) icon.monochrome else null) ?: icon.foreground
        } else icon
        if (src == null) return false
        val tmp = Bitmap.createBitmap(W, W, Bitmap.Config.ARGB_8888)
        src.setBounds(0, 0, W, W)
        src.draw(Canvas(tmp))
        return drawMask(c, t, tmp, r, s, mult, true)
    }

    /** Crops a logo bitmap (alpha = shape) to its visible part, sizes it like every other logo, centers and tints it. */
    private fun drawMask(c: Canvas, t: IconTheme, tmp: Bitmap, r: RectF, s: Float, mult: Float, blobCheck: Boolean): Boolean {
        val w = tmp.width
        val px = IntArray(w * w)
        tmp.getPixels(px, 0, w, 0, 0, w, w)
        val mask = BooleanArray(w * w)
        var minX = w; var minY = w; var maxX = -1; var maxY = -1; var on = 0
        for (y in 0 until w) for (x in 0 until w) {
            if ((px[y * w + x] ushr 24) > 40) {
                mask[y * w + x] = true; on++
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
            }
        }
        if (on < 40) return false // empty
        val bw = maxX - minX + 1; val bh = maxY - minY + 1
        val fill = on / (bw * bh).toFloat()
        if (blobCheck) {
            val holes = holes(mask, w, minX, minY, maxX, maxY)
            if (fill > 0.9f || (fill > 0.68f && holes < 0.015f * bw * bh)) return false // solid blob: a white tint would hide the logo
        }
        val optical = 1f - 0.12f * ((fill - 0.5f).coerceIn(0f, 0.4f) / 0.4f) // dense shapes look bigger, so shrink them a little
        val scale = s * t.logoPct / 100f * mult * optical / max(bw, bh)
        val dw = bw * scale; val dh = bh * scale
        val cx = (r.left + r.right) / 2; val cy = (r.top + r.bottom) / 2
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { colorFilter = PorterDuffColorFilter(t.tintColor, PorterDuff.Mode.SRC_IN) }
        c.drawBitmap(tmp, Rect(minX, minY, maxX + 1, maxY + 1), RectF(cx - dw / 2, cy - dh / 2, cx + dw / 2, cy + dh / 2), paint)
        return true
    }

    /**
     * Auto failed (solid block behind the logo): draw the whole icon, desaturate it, invert it if its
     * background is light, and pull the background down so it sits on the dark plate.
     * Returns false if the icon is flat or empty (then a letter is used).
     */
    private fun grayFallback(c: Canvas, icon: Drawable, r: RectF, mult: Float): Boolean {
        val tmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        drawOriginal(Canvas(tmp), icon, r, mult)
        val w = r.width(); val h = r.height()
        fun lum(x: Float, y: Float): Float? {
            val px = tmp.getPixel(x.toInt().coerceIn(0, S - 1), y.toInt().coerceIn(0, S - 1))
            if (Color.alpha(px) < 200) return null
            return 0.299f * Color.red(px) + 0.587f * Color.green(px) + 0.114f * Color.blue(px)
        }
        var sum = 0f; var n = 0
        for (k in 0..8) {
            val f = 0.3f + 0.05f * k
            val pts = listOf(
                (r.left + f * w) to (r.top + 0.07f * h), (r.left + f * w) to (r.bottom - 0.07f * h),
                (r.left + 0.07f * w) to (r.top + f * h), (r.right - 0.07f * w) to (r.top + f * h)
            )
            for ((x, y) in pts) lum(x, y)?.let { sum += it; n++ }
        }
        if (n == 0) return false
        var bg = sum / n
        var lo = 255f; var hi = 0f
        for (i in 0 until 12) for (j in 0 until 12) {
            val v = lum(r.left + w * (0.2f + 0.6f * i / 11f), r.top + h * (0.2f + 0.6f * j / 11f)) ?: continue
            lo = min(lo, v); hi = max(hi, v)
        }
        if (hi - lo < 25f) return false // flat or empty
        val m = ColorMatrix().apply { setSaturation(0f) }
        if (bg > 153f) { // light background: invert
            m.postConcat(ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
            bg = 255f - bg
        }
        val a = 229f / max(255f - bg, 40f) // background -> about 26/255, white stays white
        val o = 26f - a * bg
        m.postConcat(ColorMatrix(floatArrayOf(a, 0f, 0f, 0f, o, 0f, a, 0f, 0f, o, 0f, 0f, a, 0f, o, 0f, 0f, 0f, 1f, 0f)))
        c.drawBitmap(tmp, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(m) })
        return true
    }

    /** Number of transparent pixels inside the logo box that are not connected to its border (real holes). */
    private fun holes(mask: BooleanArray, stride: Int, minX: Int, minY: Int, maxX: Int, maxY: Int): Int {
        val w = maxX - minX + 1; val h = maxY - minY + 1
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        var sp = 0
        fun push(x: Int, y: Int) {
            val i = y * w + x
            if (!seen[i] && !mask[(y + minY) * stride + x + minX]) { seen[i] = true; stack[sp++] = i }
        }
        for (x in 0 until w) { push(x, 0); push(x, h - 1) }
        for (y in 0 until h) { push(0, y); push(w - 1, y) }
        while (sp > 0) {
            val i = stack[--sp]; val x = i % w; val y = i / w
            if (x > 0) push(x - 1, y)
            if (x < w - 1) push(x + 1, y)
            if (y > 0) push(x, y - 1)
            if (y < h - 1) push(x, y + 1)
        }
        var reached = 0
        for (b in seen) if (b) reached++
        var transparent = 0
        for (y in 0 until h) for (x in 0 until w) if (!mask[(y + minY) * stride + x + minX]) transparent++
        return transparent - reached
    }

    /** Original colors: adaptive background + foreground clipped to our shape (no system corners). */
    private fun drawOriginal(c: Canvas, icon: Drawable, r: RectF, mult: Float) {
        val cx = (r.left + r.right) / 2; val cy = (r.top + r.bottom) / 2
        if (icon is AdaptiveIconDrawable) {
            val box = r.width() * 1.5f * mult / 2
            val l = (cx - box).toInt(); val tp = (cy - box).toInt(); val rt = (cx + box).toInt(); val bt = (cy + box).toInt()
            icon.background?.let { it.setBounds(l, tp, rt, bt); it.draw(c) }
            icon.foreground?.let { it.setBounds(l, tp, rt, bt); it.draw(c) }
        } else {
            val box = r.width() * 0.84f * mult / 2
            icon.setBounds((cx - box).toInt(), (cy - box).toInt(), (cx + box).toInt(), (cy + box).toInt())
            icon.draw(c)
        }
    }

    private fun drawCustom(ctx: Context, c: Canvas, pkg: String, s: Float, mult: Float): Boolean {
        val f = File(ctx.filesDir, "icon_$pkg.png")
        if (!f.exists()) return false
        val b = BitmapFactory.decodeFile(f.path) ?: return false
        val h = s * 0.33f * mult
        c.drawBitmap(b, null, RectF(s / 2 - h, s * 0.49f - h, s / 2 + h, s * 0.49f + h), Paint(Paint.FILTER_BITMAP_FLAG))
        return true
    }

    private fun letter(ctx: Context, c: Canvas, t: IconTheme, pkg: String, s: Float, mult: Float) {
        val pm = ctx.packageManager
        val l = try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { "?" }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t.tintColor; textSize = s * 0.4f * mult; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
        c.drawText(l.take(1).uppercase(), s / 2, s * 0.49f - (p.ascent() + p.descent()) / 2, p)
    }

    /** Drawn line camera, so camera apps never become a white blob. */
    private fun cameraGlyph(c: Canvas, t: IconTheme, s: Float, mult: Float) {
        val u = s * t.logoPct / 100f * mult
        val cx = s / 2; val cy = s * 0.49f + u * 0.04f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = u * 0.075f; color = t.tintColor
            strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }
        val body = RectF(cx - u / 2, cy - u * 0.34f, cx + u / 2, cy + u * 0.34f)
        c.drawRoundRect(body, u * 0.16f, u * 0.16f, p)
        c.drawPath(Path().apply {
            moveTo(cx - u * 0.2f, body.top); lineTo(cx - u * 0.12f, body.top - u * 0.1f)
            lineTo(cx + u * 0.12f, body.top - u * 0.1f); lineTo(cx + u * 0.2f, body.top)
        }, p)
        c.drawCircle(cx, body.centerY(), u * 0.2f, p)
    }
}


/** Stock glyphs from the bundled Lawnicons pack (Apache-2.0): package name -> single-color outline glyph. */
object Lawn {
    private var map: HashMap<String, String>? = null

    @Synchronized
    private fun map(ctx: Context): HashMap<String, String> {
        map?.let { return it }
        val m = HashMap<String, String>(20000)
        try {
            ctx.applicationContext.assets.open("lawn_map.txt").bufferedReader().useLines { lines ->
                for (l in lines) { val i = l.indexOf(' '); if (i > 0) m[l.substring(0, i)] = l.substring(i + 1) }
            }
        } catch (_: Exception) {}
        map = m
        return m
    }

    /** The glyph as a bitmap whose alpha is the shape, or null if the pack has no glyph for this app. */
    fun glyph(ctx: Context, pkg: String): Bitmap? {
        val name = map(ctx)[pkg] ?: return null
        return byName(ctx, name, false)
    }

    /** A glyph by its pack name (e.g. "headphones"), optionally cropped to its visible part. */
    fun byName(ctx: Context, name: String, crop: Boolean = true): Bitmap? {
        val b = try {
            val src = ctx.applicationContext.assets.open("lawn/$name.png").use { BitmapFactory.decodeStream(it) } ?: return null
            val w = src.width; val h = src.height
            val px = IntArray(w * h)
            src.getPixels(px, 0, w, 0, 0, w, h)
            for (i in px.indices) px[i] = ((px[i] and 0xFF) shl 24) or 0xFFFFFF // grey level -> alpha
            Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        } catch (_: Exception) { null } ?: return null
        if (!crop) return b
        var x0 = b.width; var y0 = b.height; var x1 = -1; var y1 = -1
        for (y in 0 until b.height) for (x in 0 until b.width) if ((b.getPixel(x, y) ushr 24) > 40) {
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        return if (x1 < x0) b else Bitmap.createBitmap(b, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }
}
