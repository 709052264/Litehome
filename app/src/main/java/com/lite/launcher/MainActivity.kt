package com.lite.launcher

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.animation.LinearInterpolator
import android.view.animation.DecelerateInterpolator
import android.app.Activity
import android.app.Dialog
import android.app.role.RoleManager
import android.content.*
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.app.NotificationManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.AlarmClock
import android.os.Process
import android.content.pm.LauncherApps
import java.util.Calendar
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.InputType
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.File

class MainActivity : Activity() {
    private class A(val label: String, val pkg: String)

    private lateinit var clockView: DepthClockView
    private lateinit var battRing: BatteryRing
    private lateinit var battLabel: TextView
    private lateinit var battValue: TextView
    private lateinit var musicTitle: TextView
    private lateinit var musicArtist: TextView
    private lateinit var musicArt: ImageView
    private lateinit var playGlyph: GlyphView
    private lateinit var dock: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var bottomStack: LinearLayout
    private val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    private val listenerName by lazy { ComponentName(this, MediaListener::class.java) }
    private var ctrl: MediaController? = null
    private var pendingPkg = ""
    private var searchDirty = false
    private lateinit var rootFl: FrameLayout
    private var floatWin: View? = null
    private var floatOpen = false
    private var floatRestore: (() -> Unit)? = null
    private var floatIme = false
    private var floatAbove = false
    private var floatContent: View? = null
    private var floatContentH = 0
    private var heldRow: View? = null
    private var heldPkg = ""
    private lateinit var homeLayer: FrameLayout
    private var lastBatt: Intent? = null
    private var navB = 0
    private val gut = 26 // dp kept free on the right for the app drawer strip (music + Do Not Disturb cards)
    private lateinit var strip: DrawerStrip
    private lateinit var scrim: View
    private lateinit var searchDim: View
    private lateinit var dragBlock: LinearLayout
    private var blockTop = 0
    private var spacerView: View? = null // the empty space above the drawer list
    private var bottomSpacerView: View? = null // room added below the list for the last letters
    private var savedScroll = 0
    private var contentMode = 0 // 0 app list, 1 favorites, 2 Lite Home menu
    private var listBuilt = false
    private var wasOpen = false
    private lateinit var drawerList: FrameLayout
    private lateinit var drawerScroll: ScrollView
    private lateinit var drawerCol: LinearLayout
    private lateinit var fab: FrameLayout
    private lateinit var searchPill: LinearLayout
    private lateinit var searchEdit: EditText
    private var drawerOpen = false
    set(v) { field = v; if (::strip.isInitialized) strip.full = v }
    private var searching = false
    private var imeSeen = false
    private var imeB = 0
    private var topB = 0
    private var curFx = 0f
    private var fxAnim: ValueAnimator? = null
    private var groups: Map<String, List<A>> = emptyMap()
    private var keys: List<String> = emptyList()
    private var drawerApps: List<A> = emptyList()
    private var shortcutApps: List<A> = emptyList() // web apps pinned to Lite Home (see PwaShortcuts)
    private val heads = HashMap<String, View>()
    private lateinit var flashRing: BtRing
    private lateinit var flashValue: TextView
    private lateinit var dndRing: BtRing
    private lateinit var dndValue: TextView
    private var torchOn = false
    private var torchId: String? = null
    private var allApps: List<A> = emptyList()
    private var newApps: Set<String> = emptySet()
    private lateinit var eq: EqView
    private var rearrange = false
    private var donePill: View? = null
    private val wiggles = ArrayList<ObjectAnimator>()
    private var autoRun: Runnable? = null

    // The phone's own serif/mono/casual all fall back to one font on ColorOS, so the real fonts ship inside the app (assets/fonts, OFL licence in assets/FONT_LICENSES.txt)
    private fun bundled(file: String): Typeface = try { Typeface.createFromAsset(assets, "fonts/$file.ttf") } catch (_: Exception) { Typeface.DEFAULT_BOLD }
    private val faces by lazy {
        listOf(
            "Condensed" to Typeface.create("sans-serif-condensed", Typeface.BOLD),
            "Bebas" to bundled("bebas"),
            "Anton" to bundled("anton"),
            "Heavy" to bundled("heavy"),
            "Serif" to bundled("serif"),
            "Mono" to bundled("mono"),
            "Bungee" to bundled("bungee"),
            "Elegant" to bundled("elegant"),
            "Wide" to bundled("wide"),
            "Block" to bundled("block")
        )
    }
    private val dateFmts = arrayOf("d MMM  EEE", "EEEE, d MMMM", "dd/MM/yyyy", "")
    private val dateLabels = listOf("21 Nov  Sat", "Saturday, 21 November", "21/11/2026", "Off")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * resources.displayMetrics.density
    private fun h24() = prefs.getBoolean("h24", DateFormat.is24HourFormat(this))

    // ---------- view helpers ----------
    private fun value() = LText(this).apply {
        setTextColor(Color.WHITE); textSize = 20f; typeface = Typeface.DEFAULT_BOLD
        maxLines = 1; ellipsize = TextUtils.TruncateAt.END
    }
    private fun label(s: String) = LText(this).apply {
        text = s; textSize = 13f; setTextColor(Color.argb(180, 255, 255, 255)); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
    }
    private fun card(v: LinearLayout) = v.apply {
        setPadding(dp(16), dp(14), dp(16), dp(14))
        val th = IconTheme.load(prefs)
        background = GlassDrawable(dpf(22f), dpf(1.6f), false, th.rim, th.shine, false)
    }
    private fun column(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        views.forEach { addView(it) }
    }

    /** Shrinks slightly while pressed. Never consumes the touch. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun <T : View> T.pressable(): T {
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
        return this
    }

    @Suppress("DEPRECATION")
    private fun View.hold(action: () -> Unit) {
        setOnLongClickListener {
            action(); true
        }
    }

    // ---------- bottom sheets ----------
    private fun sheet(dim: Boolean, content: View, lift: Int = 0): Dialog {
        val d = Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
        content.background = GradientDrawable().apply {
            setColor(Color.rgb(24, 24, 28))
            val r = dp(24).toFloat(); val b = if (lift > 0) r else 0f
            cornerRadii = floatArrayOf(r, r, r, r, b, b, b, b)
        }
        content.setPadding(dp(20), dp(18), dp(20), if (lift > 0) dp(18) else dp(28))
        d.setContentView(content)
        d.window?.apply {
            setLayout(MATCH_PARENT, WRAP_CONTENT); setGravity(Gravity.BOTTOM)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setWindowAnimations(R.style.SheetAnim)
            if (!dim) clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val lp = attributes; lp.y = lift; attributes = lp
        }
        d.show()
        return d
    }

    /** Space taken by the search bar and dock, so panels can sit above them. */
    private fun lift() = if (::bottomStack.isInitialized && panel.height > 0) bottomStack.height - panel.height else 0

    private fun menuSheet(labels: List<String>, onPick: (Int) -> Unit) {
        var d: Dialog? = null
        val col = column()
        labels.forEachIndexed { i, t ->
            col.addView(LText(this).apply {
                    text = t; textSize = 17f; setTextColor(Color.WHITE); setPadding(dp(8), dp(16), dp(8), dp(16))
                    setOnClickListener { d?.dismiss(); onPick(i) }
            })
        }
        d = sheet(true, col)
    }

    private fun chips(opts: List<String>, current: () -> Int, onPick: (Int) -> Unit): View {
        val rowL = LinearLayout(this)
        val views = ArrayList<TextView>()
        fun paint() = views.forEachIndexed { i, v ->
            val on = i == current()
            v.setTextColor(if (on) Color.BLACK else Color.WHITE)
            v.background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(if (on) Color.WHITE else Color.argb(40, 255, 255, 255)) }
        }
        opts.forEachIndexed { i, o ->
            val v = LText(this).apply { text = o; textSize = 14f; setPadding(dp(14), dp(8), dp(14), dp(8)); setOnClickListener { onPick(i); paint() } }
            views += v
            rowL.addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(8); topMargin = dp(6); bottomMargin = dp(10) })
        }
        paint()
        return HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(rowL) }
    }

    private fun slider(name: String, key: String, def: Int, max: Int, after: () -> Unit): View {
        val sb = SeekBar(this).apply {
            this.max = max; progress = prefs.getInt(key, def)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { prefs.edit().putInt(key, p).apply(); after() }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        return column(label(name), sb)
    }

    private fun setInt(key: String, v: Int, after: () -> Unit) { prefs.edit().putInt(key, v).apply(); after() }

    // ---------- floating glass window (used by every settings screen) ----------
    private fun fadeViews(vararg vs: View, out: Boolean) {
        for (v in vs) {
            v.animate().cancel()
            if (!out) v.visibility = if (v === bottomStack && homeList()) View.GONE else View.VISIBLE
            v.animate().setStartDelay(0).alpha(if (out) 0f else 1f).setDuration(220).withEndAction { if (out && floatOpen) v.visibility = View.INVISIBLE }.start()
        }
    }

    /** Space from the bottom of the screen up to just above the dock icons, measured from where the icons really are. */
    private fun aboveDockMargin(): Int {
        if (homeList()) return navB + dp(14)
        val rl = IntArray(2); rootFl.getLocationInWindow(rl)
        var top = Int.MAX_VALUE
        for (i in 0 until dock.childCount) {
            val ic = (dock.getChildAt(i) as? FrameLayout)?.getChildAt(0) ?: continue
            val il = IntArray(2); ic.getLocationInWindow(il); top = minOf(top, il[1] - rl[1])
        }
        if (top == Int.MAX_VALUE) { val dl = IntArray(2); dock.getLocationInWindow(dl); top = dl[1] - rl[1] }
        return rootFl.height - top + dp(10)
    }

    /** Keeps an above-the-dock window glued to the dock's top edge while the dock resizes. */
    private fun updateFloatMargin() {
        val w = floatWin ?: return
        (w.layoutParams as FrameLayout.LayoutParams).bottomMargin = aboveDockMargin()
        w.requestLayout()
    }

    private fun restoreAll() { fadeViews(homeLayer, bottomStack, panel, strip, clockView, out = false) }

    private fun showFloat(tabs: List<Pair<String, View>>, contentH: Int, fadeOut: () -> Unit, fadeIn: () -> Unit,
        aboveDock: Boolean = false, doneLabel: String = "Done", onDone: (() -> Unit)? = null, ime: Boolean = false) {
        if (floatOpen) return
        cancelRipple()
        floatOpen = true; floatRestore = fadeIn; floatIme = ime; floatAbove = aboveDock
        val th = IconTheme.load(prefs)
        val views = tabs.map { (_, v) -> ScrollView(this).apply { isVerticalScrollBarEnabled = false; isVerticalFadingEdgeEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false; defaultFocusHighlightEnabled = false; addView(v) } }
        val content = FrameLayout(this).apply { views.forEach { addView(it, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) } }
        // size the window to what is inside (the tallest tab), never taller than the height asked for
        val innerW = resources.displayMetrics.widthPixels - dp(28) - dp(36)
        val need = tabs.maxOf { (_, v) -> v.measure(View.MeasureSpec.makeMeasureSpec(innerW, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); v.measuredHeight }
        val fitH = minOf(dp(contentH), need + dp(6))
        val hp = if (tabs.size > 3) dp(11) else dp(16) // four tabs need a little less room each to fit next to Done
        val heads = tabs.map { (t, _) -> LText(this).apply { text = t; textSize = 14f; gravity = Gravity.CENTER; setPadding(hp, dp(8), hp, dp(8)) } }
        fun select(i: Int) {
            heads.forEachIndexed { k, t ->
                if (tabs.size > 1) {
                    t.background = GradientDrawable().apply { cornerRadius = dpf(20f); setColor(if (k == i) Color.WHITE else Color.argb(40, 255, 255, 255)) }
                    t.setTextColor(if (k == i) Color.BLACK else Color.WHITE)
                } else { t.setTextColor(Color.WHITE); t.typeface = Typeface.DEFAULT_BOLD; t.textSize = 18f; t.setPadding(dp(2), dp(8), dp(16), dp(8)) }
            }
            views.forEachIndexed { k, v -> v.visibility = if (k == i) View.VISIBLE else View.GONE }
        }
        heads.forEachIndexed { k, t -> t.setOnClickListener { select(k) } }
        val done = LText(this).apply { text = doneLabel; textSize = 14f; setTextColor(Color.WHITE); setPadding(dp(16), dp(8), dp(16), dp(8)); setOnClickListener { onDone?.invoke(); closeFloat() } }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            heads.forEach { addView(it, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(8) }) }
            addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
            addView(done)
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(14))
            background = GlassDrawable(dpf(28f), dpf(1f), true, 70, 20, true)
            defaultFocusHighlightEnabled = false
            isClickable = true
            addView(bar)
            addView(content, LinearLayout.LayoutParams(MATCH_PARENT, fitH).apply { topMargin = dp(10) })
            floatContent = content; floatContentH = fitH
        }
        select(0)
        val bm = if (aboveDock) aboveDockMargin() else navB + dp(14)
        rootFl.addView(card, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM).apply { setMargins(dp(14), 0, dp(14), bm) })
        floatWin = card
        card.alpha = 0f
        card.animate().alpha(1f).setDuration(240).start() // fades in, no rise, while everything else fades out
        fadeOut()
    }

    private fun closeFloat() {
        if (!floatOpen) return
        floatOpen = false
        val w = floatWin; val hadIme = floatIme; floatWin = null; floatIme = false; floatAbove = false; floatContent = null
        if (hadIme) getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(rootFl.windowToken, 0)
        w?.animate()?.alpha(0f)?.setDuration(200)?.withEndAction { rootFl.removeView(w) }?.start()
        floatRestore?.invoke(); floatRestore = null
    }

    private fun openClockWindow() {
        val rulers = HashMap<String, RulerView>()
        fun ruler(title: String, key: String, def: Int) = RulerView(this).apply {
            this.title = title; value = prefs.getInt(key, def)
            onChange = { v -> prefs.edit().putInt(key, v).apply(); applyClock() }
            rulers[key] = this
        }
        val posTab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(ruler("Size", "sizeP", 33)); addView(ruler("Left / right", "pxP", 50)); addView(ruler("Up / down", "pyP", 32))
            addView(LText(this@MainActivity).apply {
                    text = "Reset size and position"; textSize = 15f; setTextColor(Color.WHITE); setPadding(dp(2), dp(8), 0, dp(2))
                    setOnClickListener {
                        prefs.edit().putInt("sizeP", 33).putInt("pxP", 50).putInt("pyP", 32).apply(); applyClock()
                        rulers["sizeP"]?.value = 33; rulers["pxP"]?.value = 50; rulers["pyP"]?.value = 32
                    }
            })
        }
        val styleCol = column()
        styleCol.addView(label("Style"))
        styleCol.addView(chips(listOf("Stacked", "Inline", "Joined"), { prefs.getInt("style", 0) }) { setInt("style", it) { applyClock() } })
        styleCol.addView(label("Font"))
        styleCol.addView(chips(faces.map { it.first }, { prefs.getInt("face", 0) }) { setInt("face", it) { applyClock() } })
        styleCol.addView(label("Date"))
        styleCol.addView(chips(dateLabels, { prefs.getInt("date", 0) }) { setInt("date", it) { applyClock() } })
        styleCol.addView(label("Hour format"))
        styleCol.addView(chips(listOf("12 hour", "24 hour"), { if (h24()) 1 else 0 }) { prefs.edit().putBoolean("h24", it == 1).apply(); applyClock() })
        fun note(t: String) = LText(this).apply { text = t; textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), 0, dp(2), dp(6)) }
        val touchCol = column()
        touchCol.addView(label("Drag the digits to set an alarm"))
        touchCol.addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("alarmDrag", false)) 0 else 1 }) { prefs.edit().putBoolean("alarmDrag", it == 0).apply(); applyClock() })
        touchCol.addView(note("Drag the hours or the minutes up and down, let go to set it."))
        showFloat(listOf("Position" to posTab, "Style" to styleCol, "Touch" to touchCol), 372, { fadeViews(bottomStack, strip, out = true) }, { restoreAll() })
    }

    private fun applyClockTo(v: DepthClockView, gestures: Boolean) {
        if (gestures) { v.alarmDrag = prefs.getBoolean("alarmDrag", false) }
        v.config(
            prefs.getInt("style", 0), prefs.getInt("sizeP", 33) * 0.03f, h24(),
            dateFmts[prefs.getInt("date", 0)], faces[prefs.getInt("face", 0)].second,
            prefs.getInt("pxP", 50) / 100f, prefs.getInt("pyP", 32) / 100f
        )
    }

    private fun applyClock() { applyClockTo(clockView, true) }

    private fun setAlarm(h: Int, m: Int) {
        val label = if (h24()) String.format(Locale.US, "%02d:%02d", h, m) else String.format(Locale.US, "%d:%02d %s", if (h % 12 == 0) 12 else h % 12, m, if (h < 12) "AM" else "PM")
        val i = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m)
        .putExtra(AlarmClock.EXTRA_MESSAGE, "Lite Home").putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        try { startActivity(i); Toast.makeText(this, Tr.t("Alarm set for $label"), Toast.LENGTH_SHORT).show() }
        catch (_: Exception) { Toast.makeText(this, Tr.t("Couldn't set the alarm"), Toast.LENGTH_SHORT).show() }
    }

    // ---------- list home screen: a clock and apps from top to bottom (hold empty space -> Home layout) ----------
    private lateinit var homeCol: LinearLayout
    private var homeNavSeen = -1
    private var homeRegionKey = -1
    private var homeFirstRowY = -1 // vertical centre of the first app row, in px
    private var homeAnchorY = -1 // where the first app row sits at the default Icons top, in px: the letter strip is placed from here

    private fun homeList() = true // the Classic layout (cards + dock) was removed: the list is the only home screen

    private fun initHomeList() {
        homeCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        homeLayer.addView(homeCol, 1, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP or Gravity.START))
        rootFl.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> if (homeList()) layoutStrip() }
        migrateHomeLayout()
        applyHomeStyle()
    }

    /**
     * Once: Left / Top used to move the clock and the letters along with the icons. They now move only the icons,
     * so an old shift is kept as the clock's and the letter strip's own position and nothing jumps.
     */
    private fun migrateHomeLayout() {
        if (prefs.getBoolean("hlSplit", false)) return
        val dm = resources.displayMetrics
        val dxDp = (prefs.getInt("hlLeft", 33) - 33) * 1.5f
        val dyDp = dm.heightPixels * 0.8f * (prefs.getInt("hlTop", 31) - 31) / 100f / dm.density
        fun fit(v: Float) = Math.round(v).coerceIn(1, 100)
        prefs.edit()
            .putInt("hlClockLeft", fit(prefs.getInt("hlClockLeft", 50) + dxDp / 2.4f))
            .putInt("hlClockTop", fit(prefs.getInt("hlClockTop", 50) + dyDp / 4f))
            .putInt("hlStripY", fit(50f + dyDp / 6f))
            .putBoolean("hlSplit", true)
            .apply()
    }

    /** Applies the home style, clock and letter strip settings. */
    private fun applyHomeStyle() {
        bottomStack.visibility = if (homeList()) View.GONE else View.VISIBLE
        clockView.showDigits = prefs.getInt("homeClockSel", 0) == 1
        strip.hidden = !prefs.getBoolean("hlStrip", true)
        strip.restAlpha = prefs.getInt("stripDensity", 40) / 100f
        homeRegionKey = -1
        renderHomeList()
        layoutStrip()
        rootFl.post { layoutStrip() }
    }

    private fun homeAppIds(): List<String> =
    prefs.getString("homeApps", null)?.split("\n")?.filter { it.isNotEmpty() } ?: dockApps().map { it.pkg }

    private fun saveHomeApps(l: List<String>) {
        prefs.edit().putString("homeApps", l.joinToString("\n")).apply()
        renderHomeList()
    }

    private fun homeAppList(): List<A> = homeAppIds().mapNotNull { p ->
        if (PwaShortcuts.isKey(p)) shortcutApps.firstOrNull { it.pkg == p }
        else try { packageManager.getApplicationInfo(p, 0); A(labelOf(p), p) } catch (_: Exception) { null }
    }

    private fun homeClockView(): View {
        val sizeSp = 30f + prefs.getInt("hlClock", 40) * 0.6f
        val face = faces[prefs.getInt("face", 0).coerceIn(0, faces.size - 1)].second
        val tf = if (h24()) "HH:mm" else "h:mm"
        val df = when (prefs.getInt("hcDate", 0)) { 0 -> "EEE, MMM d"; 1 -> "EEEE, d MMMM"; else -> "" }
        val time = android.widget.TextClock(this).apply {
            format12Hour = tf; format24Hour = tf
            textSize = sizeSp; typeface = face; includeFontPadding = false; setTextColor(Color.WHITE)
            setOnClickListener { if (!floatOpen && !drawerOpen) openClockApp() }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(10))
            addView(shadowed(time))
            if (df.isNotEmpty()) addView(shadowed(android.widget.TextClock(this@MainActivity).apply {
                        format12Hour = df; format24Hour = df
                        textSize = sizeSp * 0.34f; includeFontPadding = false; setTextColor(Color.argb(225, 255, 255, 255))
                        setPadding(dp(2), dp(4), 0, 0)
            }))
        }
    }

    // ---------- notification counts on the icons ----------
    private fun badgeOf(pkg: String): Int = if (prefs.getBoolean("badges", true)) MediaListener.counts[pkg] ?: 0 else 0

    /** Pushes the current notification counts into the icons already on screen (home list and drawer). */
    private fun refreshBadges() {
        if (!::homeCol.isInitialized || !::drawerCol.isInitialized) return
        for (i in 0 until homeCol.childCount) {
            val row = homeCol.getChildAt(i)
            val p = row.tag as? String ?: continue
            ((row as? LinearLayout)?.getChildAt(0) as? BadgeIconView)?.count = badgeOf(p)
        }
        for (i in 0 until drawerCol.childCount) {
            val row = drawerCol.getChildAt(i) as? LinearLayout ?: continue
            val iv = row.getChildAt(0) as? BadgeIconView ?: continue
            (iv.tag as? String)?.let { iv.count = badgeOf(it) }
        }
    }

    private fun homeRow(a: A): View {
        val icon = dp(Math.round(24f + prefs.getInt("hlIcon", 47) * 0.3f))
        val gap = dp(Math.round((prefs.getInt("hlGap", 37) - 1) * 0.5f))
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, gap / 2, 0, gap - gap / 2)
            val iv = BadgeIconView(this@MainActivity)
            iv.count = badgeOf(a.pkg)
            if (PwaShortcuts.isKey(a.pkg)) iv.setImageBitmap(PwaShortcuts.icon(this@MainActivity, a.pkg))
            else iv.setImageBitmap(IconFactory.get(this@MainActivity, a.pkg))
            addView(iv, LinearLayout.LayoutParams(icon, icon))
            addView(shadowed(LText(this@MainActivity)).apply {
                    text = a.label; textSize = 14f + prefs.getInt("hlText", 44) * 0.16f; setTextColor(Color.WHITE)
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(24) })
            tag = a.pkg // the return effect finds the row by this
            setOnClickListener { launch(a.pkg) }
            setOnLongClickListener { homeAppMenu(a, this); true }
        }
    }

    /** Rebuilds the clock and the app rows. Rows that would run past the bottom margin are left out. */
    private fun renderHomeList() {
        if (!::homeCol.isInitialized) return
        homeCol.removeAllViews()
        homeFirstRowY = -1
        val dm = resources.displayMetrics
        val lp = homeCol.layoutParams as FrameLayout.LayoutParams
        // Icons left / Icons top move only the app rows. The clock has a fixed base place of its own (where the whole block
        // used to start) and Clock left / Clock top move it from there. The letter strip has its own up / down ruler.
        val baseLeft = dp(Math.round(33 * 1.5f))
        val baseTop = (dm.heightPixels * 0.8f * 31 / 100f).toInt()
        val iconsLeft = dp(Math.round(prefs.getInt("hlLeft", 33) * 1.5f))
        val iconsTop = (dm.heightPixels * 0.8f * prefs.getInt("hlTop", 31) / 100f).toInt()
        val simpleClock = prefs.getInt("homeClockSel", 0) == 0
        val clockLeft = maxOf(baseLeft + dp(Math.round((prefs.getInt("hlClockLeft", 50) - 50) * 2.4f)), 0)
        val clockTop = baseTop + dp(Math.round((prefs.getInt("hlClockTop", 50) - 50) * 4f))
        // the column starts at whichever is higher / further left, the clock or the icons, so it always covers both (touches reach the clock)
        val colLeft = if (simpleClock) minOf(iconsLeft, clockLeft) else iconsLeft
        val colTop = if (simpleClock) minOf(iconsTop, clockTop) else iconsTop
        lp.leftMargin = colLeft
        lp.rightMargin = dp(75) // fixed: the right margin is no longer adjustable
        lp.topMargin = colTop
        homeCol.layoutParams = lp
        homeAnchorY = baseTop + dp(28) // about the middle of the first row at the default Icons top
        val limit = dm.heightPixels - navB // no dock any more: apps run all the way down to the bottom bar; one that would run lower is left out
        val innerW = dm.widthPixels - iconsLeft - lp.rightMargin
        var y = iconsTop
        fun measure(v: View) = v.measure(View.MeasureSpec.makeMeasureSpec(innerW, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        if (simpleClock) {
            val c = homeClockView(); measure(c); y += c.measuredHeight
            homeAnchorY += c.measuredHeight
            c.translationX = (clockLeft - colLeft).toFloat()
            c.translationY = (clockTop - colTop).toFloat()
            homeCol.addView(c)
        }
        var firstRow = true
        if (homeList()) for (a in homeAppList()) {
            val r = homeRow(a); measure(r)
            if (y + r.measuredHeight > limit) break
            if (homeFirstRowY < 0) homeFirstRowY = y + r.measuredHeight / 2
            y += r.measuredHeight
            // the rows start at Icons left / Icons top (below the clock's height); the column itself may start higher or further left
            homeCol.addView(r, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                marginStart = iconsLeft - colLeft
                if (firstRow) topMargin = iconsTop - colTop
            })
            firstRow = false
        }
        homeCol.visibility = if (homeCol.childCount > 0) View.VISIBLE else View.GONE
        if (::strip.isInitialized) layoutStrip() // the letters line up with the first app
    }

    /** Hold an app on the home screen: the same menu as in the drawer, with the other rows faded out. */
    private fun homeAppMenu(a: A, row: View) {
        appMenu(a, row)
        if (!floatOpen || heldRow !== row) return
        for (i in 0 until homeCol.childCount) { val c = homeCol.getChildAt(i); if (c !== row) c.animate().alpha(0f).setDuration(220).start() }
        val prev = floatRestore
        floatRestore = { prev?.invoke(); for (i in 0 until homeCol.childCount) homeCol.getChildAt(i).animate().alpha(1f).setDuration(220).start() }
    }

    private fun homeLayoutWindow() {
        fun ruler(title: String, key: String, def: Int) = RulerView(this).apply {
            this.title = title; value = prefs.getInt(key, def)
            compact = true // closer together, so more of them fit
            onChange = { v -> prefs.edit().putInt(key, v).apply(); renderHomeList() }
        }
        fun note(t: String) = LText(this).apply { text = t; textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), 0, dp(2), dp(6)) }

        val style = column()
        style.addView(label("Clock"))
        style.addView(chips(listOf("Simple", "Original", "Off"), { prefs.getInt("homeClockSel", 0) }) { prefs.edit().putInt("homeClockSel", it).apply(); applyHomeStyle() })
        style.addView(label("Date under the simple clock"))
        style.addView(chips(listOf("Wed, Dec 9", "Wednesday, 9 December", "Off"), { prefs.getInt("hcDate", 0) }) { prefs.edit().putInt("hcDate", it).apply(); renderHomeList() })
        style.addView(label("Letter strip"))
        style.addView(chips(listOf("Show", "Hide"), { if (prefs.getBoolean("hlStrip", true)) 0 else 1 }) { prefs.edit().putBoolean("hlStrip", it == 0).apply(); applyHomeStyle() })
        style.addView(note("The simple clock uses the font chosen for the original clock. Hold the original clock itself for its size and position. The apps listed here come from the Apps tab. The letter strip opacity is in Drawer feel. The left edge is an invisible mirror of the letter strip: it works only while the strip is shown and plays the same animation on the right."))

        val keys = listOf("hlLeft" to 33, "hlTop" to 31, "hlClockLeft" to 50, "hlClockTop" to 50, "hlStripY" to 50, "hlGap" to 37, "hlIcon" to 47, "hlText" to 44, "hlClock" to 40)
        val names = listOf("Icons left", "Icons top", "Clock left", "Clock top", "Letters up / down", "Row spacing", "Icon size", "Text size", "Clock size")
        val rulers = HashMap<String, RulerView>()
        fun rulerFor(k: String): RulerView { val i = keys.indexOfFirst { it.first == k }; val r = ruler(names[i], k, keys[i].second); rulers[k] = r; return r }
        // the Layout tab holds the icons and the letters, the Clock tab the clock: each fits the window, so nothing has to be scrolled to
        val clockTab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            listOf("hlClockLeft", "hlClockTop", "hlClock").forEach { addView(rulerFor(it)) }
            addView(note("Clock left, Clock top and Clock size place and size the simple clock. The icons and the letter strip do not move with it."))
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            listOf("hlLeft", "hlTop", "hlIcon", "hlGap", "hlText", "hlStripY").forEach { addView(rulerFor(it)) }
            addView(note("Icons left and Icons top move only the app icons. The clock has its own tab, and the letter strip has its own Letters up / down ruler (the invisible left edge follows it). Apps that do not fit above the bottom of the screen are not shown: make the spacing or icons smaller to fit more."))
            addView(LText(this@MainActivity).apply {
                    text = "Reset layout"; textSize = 15f; setTextColor(Color.WHITE); setPadding(dp(2), dp(8), 0, dp(2))
                    setOnClickListener {
                        val e = prefs.edit(); keys.forEach { (k, d) -> e.putInt(k, d) }; e.apply()
                        keys.forEach { (k, d) -> rulers[k]?.value = d }
                        renderHomeList()
                    }
            })
        }

        val appsCol = column()
        fun fillApps() {
            appsCol.removeAllViews()
            val ids = homeAppIds()
            ids.forEachIndexed { i, p ->
                appsCol.addView(LinearLayout(this).apply {
                        gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(2), 0, dp(2))
                        addView(LText(this@MainActivity).apply { text = labelOf(p); textSize = 16f; setTextColor(Color.WHITE); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                        fun btn(t: String, act: () -> Unit) = addView(LText(this@MainActivity).apply {
                                text = t; textSize = 18f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(dp(14), dp(8), dp(14), dp(8))
                                setOnClickListener { act() }
                        })
                        btn("▲") { if (i > 0) { val l = ids.toMutableList(); l.add(i - 1, l.removeAt(i)); saveHomeApps(l); fillApps() } }
                        btn("▼") { if (i < ids.size - 1) { val l = ids.toMutableList(); l.add(i + 1, l.removeAt(i)); saveHomeApps(l); fillApps() } }
                        btn("×") { saveHomeApps(ids.filterIndexed { k, _ -> k != i }); fillApps() }
                })
            }
            if (ids.isEmpty()) appsCol.addView(note("No apps on the home screen yet."))
            appsCol.addView(LText(this).apply {
                    text = "Add apps…"; textSize = 16f; setTextColor(Color.WHITE); setPadding(dp(2), dp(12), 0, dp(4))
                    setOnClickListener {
                        closeFloat()
                        appPicker("Home apps", "Ticked apps are listed on the home screen", true, homeAppIds().toSet()) { sel ->
                            val cur = homeAppIds(); val offered = allApps.map { it.pkg }.toSet()
                            val keep = cur.filter { it in sel || it !in offered }
                            val added = sel.filter { it !in cur }.sortedBy { labelOf(it).lowercase() }
                            saveHomeApps(keep + added)
                            window.decorView.postDelayed({ homeLayoutWindow() }, 350)
                        }
                    }
            })
        }
        fillApps()

        // tall enough (about 64% of the screen) for the tallest tab, so nothing has to be scrolled to
        val winH = maxOf(430, (resources.displayMetrics.heightPixels / resources.displayMetrics.density * 0.64f).toInt())
        showFloat(listOf("Style" to style, "Layout" to layout, "Clock" to clockTab, "Apps" to appsCol), winH, { fadeViews(strip, out = true) }, { restoreAll() })
    }

    // ---------- a longer hold opens the settings screens (fewer accidental opens) ----------
    private var holdDown = false
    private var holdMoved = false
    private var holdAt = 0L
    private var holdX = 0f
    private var holdY = 0f
    private var holdRun: Runnable? = null

    /** The system's long press fires early. The settings screens wait until the finger has been down for a while without moving. */
    private fun holdLonger(then: () -> Unit) {
        val wait = 900L - (android.os.SystemClock.uptimeMillis() - holdAt)
        if (wait <= 0L) { then(); return }
        holdRun?.let { window.decorView.removeCallbacks(it) }
        val r = Runnable { holdRun = null; if (holdDown && !holdMoved) then() }
        holdRun = r
        window.decorView.postDelayed(r, wait)
    }

    // ---------- hold empty space (plain text) ----------
    @Suppress("DEPRECATION")
    /** Home menu > Language: Auto follows the phone, or force English or Chinese. */
    private fun languageWindow() {
        val col = column()
        col.addView(label("Language"))
        col.addView(chips(listOf("Auto", "English", "中文"), { when (prefs.getString("lang", "auto")) { "en" -> 1; "zh" -> 2; else -> 0 } }) {
            prefs.edit().putString("lang", when (it) { 1 -> "en"; 2 -> "zh"; else -> "auto" }).apply()
            Tr.init(this, prefs)
            recreate() // every window is built again, in the new language
        })
        col.addView(LText(this).apply {
            text = "Auto follows the phone's language: Chinese on a Chinese phone, English otherwise."
            textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), 0, dp(2), dp(6))
        })
        showFloat(listOf("Language" to col), 230, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
    }

    private fun homeMenu() {
        val shadowOn = prefs.getBoolean("stripShadow", true)
        val items = listOf<Triple<Int, String, () -> Unit>>(
            Triple(1, "Default launcher") { openHomeSettings() },
            Triple(2, "Icon style") { iconStyle() },
            Triple(3, "Home layout") { homeLayoutWindow() },
            Triple(3, "Dock") { dockSettings() },
            Triple(5, if (shadowOn) "Letter shadows: on" else "Letter shadows: off") { prefs.edit().putBoolean("stripShadow", !shadowOn).apply(); strip.shadows = !shadowOn },
            Triple(6, "Drawer feel") { drawerFeel() },
            Triple(6, "Drawer background") { drawerBackground() },
            Triple(15, "Drawer animation: ${drawerAnimName()}") { drawerAnimWindow() },
            Triple(13, if (prefs.getBoolean("retAnim", true)) "Return animation: on" else "Return animation: off") { returnAnimWindow() },
            Triple(7, "Hidden apps") { hiddenAppsPicker() },
            Triple(9, "Backup & restore") { backupMenu() },
            Triple(6, "Language") { languageWindow() }
        )
        val tint = IconTheme.load(prefs).tintColor
        val col = column()
        items.filter { !(homeList() && it.second == "Dock") }.forEach { (kind, t, act) ->
            col.addView(LinearLayout(this).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4), dp(9), dp(4), dp(9))
                    addView(MenuGlyph(this@MainActivity, kind, tint), LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(16) })
                    addView(LText(this@MainActivity).apply { text = t; textSize = 17f; setTextColor(Color.WHITE) })
                    setOnClickListener { closeFloat(); act() }
            })
        }
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
        col.addView(LText(this).apply {
                text = "Lite Home $ver"; textSize = 12f; setTextColor(Color.argb(120, 255, 255, 255)); setPadding(dp(4), dp(10), 0, dp(4))
                setOnLongClickListener { // hold for timings
                    Toast.makeText(this@MainActivity, "Home return: $lastStartMs ms in onStart, $lastFrameMs ms to first draw\nLast app scan: $lastScanMs ms (${allApps.size} apps, in the background)", Toast.LENGTH_LONG).show(); true
                }
        })
        showFloat(listOf("Lite Home" to col), minOf(690, (resources.displayMetrics.heightPixels / resources.displayMetrics.density).toInt() - 230), { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
    }

    @Suppress("DEPRECATION")

    private fun applyFeel() {
        strip.bendGain = 0.4f + prefs.getInt("bendP", 35) * 0.032f
        strip.resist = (prefs.getInt("resistP", 5) - 1) / 99f
    }

    /** How blurred and how see-through the dark layer behind the open drawer is. Shown live while this window is open. */
    private fun drawerBackground() {
        val blurNote = when {
            Build.VERSION.SDK_INT < 31 -> "The wallpaper cannot blur: that needs Android 12 or newer."
            !windowManager.isCrossWindowBlurEnabled -> "The wallpaper does not blur right now: this phone has window blur switched off (battery saver, or Developer options > Disable window-level blurs) or does not support it."
            else -> "Window blur is on, so the wallpaper blurs too."
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(RulerView(this@MainActivity).apply {
                title = "Blur (%)"; value = prefs.getInt("drBlur", 55); compact = true
                onChange = { v -> prefs.edit().putInt("drBlur", v).apply(); setHomeFx(curFx) }
            })
            addView(RulerView(this@MainActivity).apply {
                title = "Transparency (%)"; value = prefs.getInt("drTrans", 40); compact = true
                onChange = { v -> prefs.edit().putInt("drTrans", v).apply(); setHomeFx(curFx) }
            })
            addView(LText(this@MainActivity).apply {
                text = Tr.t("Blur 1 = none. Transparency 100 = no dark layer at all. The home screen behind this window shows the result.") + " " + Tr.t(blurNote)
                textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), dp(6), dp(2), dp(6))
            })
        }
        showFloat(listOf("Drawer background" to col), 300, { animateFx(1f) }, { animateFx(0f) })
    }

    private fun drawerFeel() {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(RulerView(this@MainActivity).apply {
                    title = "Bend strength"; value = prefs.getInt("bendP", 35)
                    onChange = { v -> prefs.edit().putInt("bendP", v).apply(); applyFeel() }
            })
            addView(RulerView(this@MainActivity).apply {
                    title = "Resistance"; value = prefs.getInt("resistP", 5)
                    onChange = { v -> prefs.edit().putInt("resistP", v).apply(); applyFeel() }
            })
            addView(RulerView(this@MainActivity).apply {
                    title = "Letter density on the home screen"; value = prefs.getInt("stripDensity", 40)
                    onChange = { v -> prefs.edit().putInt("stripDensity", v).apply(); strip.restAlpha = v / 100f }
            })
            addView(label("Open the app when only one matches"))
            addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("autoOne", false)) 0 else 1 }) { prefs.edit().putBoolean("autoOne", it == 0).apply() })
        }
        showFloat(listOf("Drawer feel" to col), 450, { fadeViews(homeLayer, out = true) }, { restoreAll() }) // only the letter strip stays
    }

    private fun openHomeSettings() {
        try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        catch (_: Exception) { try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) {} }
    }

    private fun iconStyle() {
        val col = column()
        col.addView(label("Icons"))
        col.addView(chips(listOf("Lite Home", "System", "Follow system"), { prefs.getInt("iconSource", 0) }) { setInt("iconSource", it) { themeChanged() } })
        col.addView(LText(this).apply { text = "Follow system: system icons in light mode, Lite Home icons in dark mode."; textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), 0, dp(2), dp(6)) })
        col.addView(label("Notification count"))
        col.addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("badges", true)) 0 else 1 }) { prefs.edit().putBoolean("badges", it == 0).apply(); refreshBadges() })
        col.addView(LText(this).apply {
            text = if (listenerEnabled()) "A red number at the top right of an app's icon: how many notifications it has showing." else "Needs notification access (the same as the music card). Tap here to allow it."
            textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), 0, dp(2), dp(6))
            if (!listenerEnabled()) setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                Toast.makeText(this@MainActivity, Tr.t("If it says the setting is unavailable: Settings > Apps > Lite Home > \u22EE > Allow restricted settings"), Toast.LENGTH_LONG).show()
            }
        })
        col.addView(label("Shape"))
        col.addView(chips(listOf("Circle", "Squircle", "Rounded"), { prefs.getInt("iconShape", 1) }) { setInt("iconShape", it) { themeChanged() } })
        showFloat(listOf("Icon style" to col), 420, { fadeViews(panel, strip, clockView, out = true) }, { restoreAll() }, aboveDock = true) // the dock stays visible
    }

    /** Theme changed: redraw the dock now, rebuild every saved icon in the background. */
    private fun themeChanged() {
        renderDock()
        IconFactory.prewarm(this) { refreshDrawerList(); IconFactory.warm(this) }
    }

    private fun dockSettings() {
        val col = column()
        col.addView(RulerView(this).apply {
                title = "Icon size"; value = Math.round(prefs.getInt("dockS", 20) * 99f / 40f) + 1
                onChange = { v -> prefs.edit().putInt("dockS", Math.round((v - 1) * 40f / 99f)).apply(); renderDock() }
        })
        col.addView(label("Number of icons"))
        col.addView(chips(listOf("3", "4", "5", "6"), { prefs.getInt("dockN", 4) - 3 }) { setInt("dockN", it + 3) { renderDock() } })
        col.addView(LText(this).apply {
                text = "Rearrange dock"; textSize = 15f; setTextColor(Color.WHITE); setPadding(0, dp(10), 0, dp(4))
                setOnClickListener { closeFloat(); startRearrange() }
        })
        col.addView(LText(this).apply {
                text = "Reset dock"; textSize = 15f; setTextColor(Color.WHITE); setPadding(0, dp(10), 0, dp(4))
                setOnClickListener { prefs.edit().putInt("dockS", 20).putInt("dockN", 4).apply(); renderDock(); closeFloat() }
        })
        showFloat(listOf("Dock" to col), 300, { fadeViews(panel, strip, clockView, out = true) }, { restoreAll() }, aboveDock = true) // the dock stays visible
    }

    // ---------- apps + full-screen picker ----------
    private var appsLoadedAt = 0L
    private var scanning = false
    private var appsDirty = true
    private var lastScanMs = 0L
    private var lastStartMs = 0L
    private var lastFrameMs = 0L
    private var started = false
    private var lateRegistered = false
    private var lastKeys: List<String> = emptyList()
    private val origLabels = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** Every launchable app (hidden ones included), with your own names applied. Looks three ways, so apps the phone's own
    *  Settings hides from launchers can show up too. */
    private fun apps(): List<A> {
        val pm = packageManager
        val map = LinkedHashMap<String, A>()
        fun add(pk: String, lbl: String) { if (pk != packageName && pk !in map) { origLabels[pk] = lbl; map[pk] = A(prefs.getString("ren_$pk", null)?.takeIf { it.isNotBlank() } ?: lbl, pk) } }
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(i, 0).forEach { add(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        val viaLauncher = ArrayList<String>()
        try {
            getSystemService(LauncherApps::class.java)?.getActivityList(null, Process.myUserHandle())?.forEach { la ->
                val pk = la.applicationInfo.packageName
                if (pk != packageName && pk !in map) { viaLauncher += la.label.toString(); add(pk, la.label.toString()) }
            }
        } catch (_: Exception) {}
        val viaPackages = ArrayList<String>()
        try {
            pm.getInstalledApplications(0).forEach { ai ->
                if (ai.packageName != packageName && ai.packageName !in map && pm.getLaunchIntentForPackage(ai.packageName) != null) {
                    val l = pm.getApplicationLabel(ai).toString(); viaPackages += l; add(ai.packageName, l)
                }
            }
        } catch (_: Exception) {}
        return map.values.sortedBy { pinyinOf(it.label).lowercase() }
    }
    private var pkgSig = -1
    private var rescanAfter = false
    /** A cheap fingerprint of the installed packages. An app installed or removed while the launcher is stopped sends it no broadcast, so this is how that is noticed. */
    private fun installedSig(): Int = try {
        val l = packageManager.getInstalledApplications(0)
        var h = l.size
        for (ai in l) h += ai.packageName.hashCode()
        h
    } catch (_: Exception) { -1 }

    /** Re-reads the installed apps on a background thread, so returning home never waits for it. Skipped while the cache is fresh. */
    private fun scheduleScan(force: Boolean = false) {
        if (scanning) { if (force) rescanAfter = true; return } // something changed during a scan: scan again when it is done
        val stale = System.currentTimeMillis() - appsLoadedAt > 10 * 60 * 1000L
        if (!force && !appsDirty && !stale && allApps.isNotEmpty()) {
            // the list looks fresh, but an app may have been installed or removed while the launcher was stopped: check cheaply, off the main thread
            Thread { if (installedSig() != pkgSig) runOnUiThread { appsDirty = true; scheduleScan(true) } }.start()
            return
        }
        scanning = true
        Thread {
            val t0 = android.os.SystemClock.elapsedRealtime()
            val sig = installedSig()
            val list = try { apps() } catch (_: Exception) { null }
            val ms = android.os.SystemClock.elapsedRealtime() - t0
            runOnUiThread {
                scanning = false
                if (list != null) {
                    lastScanMs = ms; appsLoadedAt = System.currentTimeMillis(); appsDirty = false; pkgSig = sig
                    if (list.map { it.pkg to it.label } != allApps.map { it.pkg to it.label }) { allApps = list; loadDrawerData() }
                }
                if (rescanAfter) { rescanAfter = false; scheduleScan(true) }
            }
        }.start()
    }

    private fun hiddenSet(): Set<String> = prefs.getStringSet("hidden", emptySet()) ?: emptySet()
    private fun labelOf(pkg: String): String = allApps.firstOrNull { it.pkg == pkg }?.label
    ?: try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg }
    private fun launch(pkg: String) {
        lastLaunchPkg = pkg; lastLaunchMs = android.os.SystemClock.elapsedRealtime() // for the return effect
        if (PwaShortcuts.isKey(pkg)) { markSeen(pkg); PwaShortcuts.start(this, pkg); return }
        markSeen(pkg)
        val li = packageManager.getLaunchIntentForPackage(pkg)
        if (li != null) { try { startActivity(li); return } catch (_: Exception) {} }
        try { // apps the normal lookup can't start: go through the launcher service
            val la = getSystemService(LauncherApps::class.java)
            la.getActivityList(pkg, Process.myUserHandle()).firstOrNull()?.let { la.startMainActivity(it.componentName, Process.myUserHandle(), null, null) }
        } catch (_: Exception) {}
    }
    private fun markSeen(pkg: String) {
        if (pkg !in newApps) return
        val st = HashSet(prefs.getStringSet("seen", emptySet()) ?: emptySet()); st.add(pkg)
        prefs.edit().putStringSet("seen", st).apply()
        newApps = newApps - pkg
    }
    private fun openClockApp() = tryStart(Intent(AlarmClock.ACTION_SHOW_ALARMS))
    private fun icon(pkg: String): Drawable? = try { packageManager.getApplicationIcon(pkg) } catch (_: Exception) { null }

    private fun appPicker(title: String, hint: String?, multi: Boolean, chosen: Set<String>, done: (Set<String>) -> Unit) {
        val all = if (allApps.isEmpty()) apps() else allApps // already loaded: opens at once (hidden apps included)
        val sel = chosen.toMutableSet()
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun fill(q: String) {
            grid.removeAllViews()
            all.filter { it.label.contains(q, true) }.chunked(4).forEach { rowApps ->
                val r = LinearLayout(this)
                for (k in 0 until 4) {
                    val a = rowApps.getOrNull(k)
                    val cell = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(8), 0, dp(8))
                        if (a != null) {
                            val ring = FrameLayout(this@MainActivity)
                            ring.addView(ImageView(this@MainActivity).apply { setImageBitmap(IconFactory.get(this@MainActivity, a.pkg)) }, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
                            val badge = LText(this@MainActivity).apply {
                                text = "\u2713"; textSize = 12f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
                                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
                            }
                            ring.addView(badge, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP or Gravity.END))
                            fun upd() {
                                val on = multi && a.pkg in sel
                                badge.visibility = if (on) View.VISIBLE else View.GONE
                                ring.background = if (on) GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(Color.argb(40, 255, 255, 255)); setStroke(dp(2), Color.WHITE) } else null
                            }
                            upd()
                            addView(ring, LinearLayout.LayoutParams(dp(64), dp(64)))
                            addView(LText(this@MainActivity).apply { text = a.label; textSize = 12f; setTextColor(Color.WHITE); maxLines = 1; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER })
                            setOnClickListener { if (multi) { if (!sel.add(a.pkg)) sel.remove(a.pkg); upd() } else { closeFloat(); done(setOf(a.pkg)) } }
                        }
                    }
                    r.addView(cell, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                }
                grid.addView(r)
            }
        }
        val search = EditText(this).apply {
            this.hint = Tr.t("Search apps"); setHintTextColor(Color.argb(140, 255, 255, 255)); setTextColor(Color.WHITE); setSingleLine()
            background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Color.argb(40, 255, 255, 255)) }
            setPadding(dp(18), dp(12), dp(18), dp(12))
            addTextChangedListener(object : TextWatcher {
                    override fun afterTextChanged(s: Editable?) = fill(s.toString())
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (hint != null) addView(label(hint))
            addView(search, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(6); bottomMargin = dp(6) })
            addView(grid)
        }
        fill("")
        val h = ((resources.displayMetrics.heightPixels * 0.56f) / resources.displayMetrics.density).toInt()
        showFloat(listOf(title to col), h, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() },
            doneLabel = if (multi) "Save" else "Cancel", onDone = if (multi) ({ done(sel) }) else null, ime = true)
    }

    // ---------- hold an app in the drawer ----------
    private fun uninstall(pkg: String) {
        val sys = try { (packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM) != 0 } catch (_: Exception) { false }
        if (sys) { Toast.makeText(this, Tr.t("System apps can't be uninstalled"), Toast.LENGTH_SHORT).show(); return }
        try { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))) } catch (_: Exception) {}
    }

    /** App info, Uninstall and every icon option for one app (used by the drawer and the dock). */
    private fun appOptions(pkg: String): LinearLayout {
        fun item(text: String, action: () -> Unit) = LText(this).apply {
            this.text = text; textSize = 16f; setTextColor(Color.WHITE); setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { closeFloat(); action() }
        }
        val col = column()
        col.addView(item("App info") { try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))) } catch (_: Exception) {} })
        col.addView(item("Uninstall") { uninstall(pkg) })
        col.addView(item("Rename") { renameApp(pkg) })
        col.addView(item(if (pkg in hiddenSet()) "Show in drawer" else "Hide from drawer") { setHidden(pkg, pkg !in hiddenSet()) })
        col.addView(label("Icon"))
        if (IconFactory.needsReview(this, pkg)) col.addView(label("Auto couldn't make a clean logo for this app."))
        val modes = listOf(0, 4, 5, 6, 1, 2, 3)
        col.addView(chips(listOf("Auto", "Layer", "Grayscale", "Stock glyph", "Original", "Letter", "Own image"), { modes.indexOf(prefs.getInt("im_$pkg", 0)).coerceAtLeast(0) }) { i ->
                val m = modes[i]
                if (m == 3 && !File(filesDir, "icon_$pkg.png").exists()) { closeFloat(); pickImage(pkg) } else setMode(pkg, m)
        })
        col.addView(label("Logo size"))
        val sizes = listOf(80, 90, 100, 110, 120)
        col.addView(chips(sizes.map { "$it%" }, { sizes.indexOf(prefs.getInt("ils_$pkg", 100)).let { if (it < 0) 2 else it } }) { i ->
                setInt("ils_$pkg", sizes[i]) { iconChanged() }
        })
        col.addView(item("Pick new image") { pickImage(pkg) })
        return col
    }

    /** Web apps (PWAs) pinned to Lite Home from the browser. Re-read whenever we come back home; the drawer is rebuilt only if they changed. */
    private fun refreshShortcuts(force: Boolean = false) {
        val now = PwaShortcuts.list(this).map { A(PwaShortcuts.labelOf(it), PwaShortcuts.keyOf(it)) }
        if (!force && now.map { it.pkg to it.label } == shortcutApps.map { it.pkg to it.label }) return
        shortcutApps = now
        if (allApps.isNotEmpty()) loadDrawerData()
    }

    /** Hold menu of a pinned web app: it can only be removed from Lite Home (the web app itself stays in the browser). */
    private fun shortcutOptions(key: String): LinearLayout {
        val col = column()
        col.addView(LText(this).apply {
                text = "Remove from Lite Home"; textSize = 16f; setTextColor(Color.WHITE); setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { closeFloat(); PwaShortcuts.unpin(this@MainActivity, key); refreshShortcuts(true) }
        })
        return col
    }

    private fun appMenu(a: A, row: View) {
        val pkg = a.pkg
        val col = if (PwaShortcuts.isKey(pkg)) shortcutOptions(pkg) else appOptions(pkg)
        heldRow = row; heldPkg = pkg
        // the held app glides to a fixed spot a fifth of the way down; the window sits just below it
        val loc = IntArray(2); row.getLocationOnScreen(loc)
        val dy = resources.displayMetrics.heightPixels * 0.22f - loc[1]
        showFloat(listOf(a.label to col), 400, {
                hideFab()
                fadeViews(strip, out = true)
                for (i in 0 until drawerCol.childCount) { val c = drawerCol.getChildAt(i); if (c !== row) c.animate().alpha(0f).setDuration(220).start() }
                row.animate().translationY(dy).setDuration(300).setInterpolator(DecelerateInterpolator(1.6f)).start()
            }, {
                heldRow = null
                row.animate().translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator(1.4f)).start() // glides back where it was
                fadeViews(strip, out = false)
                for (i in 0 until drawerCol.childCount) drawerCol.getChildAt(i).animate().alpha(1f).setDuration(220).start()
                if (drawerOpen) showFab()
        })
    }

    /** Hold an icon in the dock: the same window, with the dock still visible. */
    private fun dockAppMenu(slot: Int, pkg: String) {
        val col = appOptions(pkg)
        col.addView(LText(this).apply {
                text = "Change app"; textSize = 16f; setTextColor(Color.WHITE); setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { closeFloat(); pickDock(slot) }
            }, 0)
        val label = labelOf(pkg)
        showFloat(listOf(label to col), 400, { fadeViews(panel, strip, clockView, out = true) }, { restoreAll() }, aboveDock = true)
    }

    private fun setHidden(pkg: String, hide: Boolean) {
        val st = HashSet(hiddenSet()); if (hide) st.add(pkg) else st.remove(pkg)
        prefs.edit().putStringSet("hidden", st).apply()
        loadDrawerData()
        Toast.makeText(this, if (hide) Tr.t("Hidden. Bring it back from Hidden apps in the home menu") else Tr.t("Back in the drawer"), Toast.LENGTH_LONG).show()
    }

    private fun hiddenAppsPicker() = appPicker("Hidden apps", "Ticked apps stay out of the drawer and search", true, hiddenSet().toSet()) {
        prefs.edit().putStringSet("hidden", HashSet(it)).apply(); loadDrawerData()
    }

    private fun renameApp(pkg: String) {
        val edit = EditText(this).apply {
            hint = "App name"; setHintTextColor(Color.argb(140, 255, 255, 255)); setTextColor(Color.WHITE); textSize = 17f; setSingleLine()
            background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Color.argb(40, 255, 255, 255)) }
            setPadding(dp(18), dp(12), dp(18), dp(12))
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setText(labelOf(pkg)); setSelection(text.length)
        }
        fun save() {
            val t = edit.text.toString().trim()
            val e = prefs.edit(); if (t.isEmpty()) e.remove("ren_$pkg") else e.putString("ren_$pkg", t); e.apply()
            loadDrawerData()
        }
        val col = column(label("Name shown in the drawer and search"), edit)
        col.addView(LText(this).apply {
                text = "Reset to the original name"; textSize = 15f; setTextColor(Color.WHITE); setPadding(0, dp(12), 0, dp(4))
                setOnClickListener { prefs.edit().remove("ren_$pkg").apply(); closeFloat(); loadDrawerData() }
        })
        edit.setOnEditorActionListener { _, _, _ -> save(); closeFloat(); true }
        showFloat(listOf("Rename" to col), 170, {
                fadeViews(homeLayer, strip, out = true)
                if (drawerOpen) { drawerList.animate().alpha(0f).setDuration(220).start(); hideFab() }
            }, {
                restoreAll()
                if (drawerOpen) { drawerList.animate().alpha(1f).setDuration(220).start(); showFab() }
            }, doneLabel = "Save", onDone = { save() }, ime = true)
        edit.requestFocus()
        edit.postDelayed({ getSystemService(InputMethodManager::class.java).showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT) }, 260)
    }

    /** Fades out the clock, cards, search bar and letter strip, so only the system wallpaper is left. */
    private fun hideHome(hide: Boolean) {
        val vs = listOfNotNull(panel, strip, clockView).toTypedArray()
        fadeViews(*vs, out = hide)
        if (hide) window.decorView.postDelayed({ if (rearrange) vs.forEach { it.visibility = View.INVISIBLE } }, 260)
    }

    // ---------- rearrange dock (wiggle mode) ----------
    private fun startRearrange() {
        if (rearrange) return
        cancelRipple()
        rearrange = true
        renderDock()
        hideHome(true)
        val pill = LText(this).apply {
            text = "Done"; textSize = 15f; setTextColor(Color.BLACK); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setPadding(dp(28), dp(10), dp(28), dp(10))
            background = GradientDrawable().apply { cornerRadius = dpf(24f); setColor(Color.WHITE) }
            setOnClickListener { endRearrange() }
        }
        pill.alpha = 0f
        donePill = pill
        dock.post {
            if (!rearrange || donePill !== pill) return@post
            val dl = IntArray(2); dock.getLocationInWindow(dl)
            val rl = IntArray(2); rootFl.getLocationInWindow(rl)
            var top = dl[1] - rl[1]
            for (i in 0 until dock.childCount) { val ic = (dock.getChildAt(i) as? FrameLayout)?.getChildAt(0) ?: continue; val il = IntArray(2); ic.getLocationInWindow(il); top = minOf(top, il[1] - rl[1]) }
            rootFl.addView(pill, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = rootFl.height - top + dp(10) })
            pill.animate().alpha(1f).setDuration(200).start()
        }
    }

    private fun endRearrange() {
        if (!rearrange) return
        rearrange = false
        donePill?.let { pl -> if (pl.parent != null) pl.animate().alpha(0f).setDuration(150).withEndAction { rootFl.removeView(pl) }.start() }
        donePill = null
        hideHome(false)
        renderDock()
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun dragSlot(i: Int, n: Int): View.OnTouchListener {
        var startX = 0f; var to = i
        return View.OnTouchListener { v, e ->
            val sw = dock.width.toFloat() / n
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.rawX; to = i
                    v.parent.requestDisallowInterceptTouchEvent(true)
                    v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(120).start(); v.translationZ = dp(8).toFloat()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - startX).coerceIn(-i * sw, (n - 1 - i) * sw)
                    v.translationX = dx
                    to = ((i * sw + sw / 2 + dx) / sw).toInt().coerceIn(0, n - 1)
                    for (j in 0 until n) if (j != i) {
                        val tx = when { i < to && j in (i + 1)..to -> -sw; i > to && j in to until i -> sw; else -> 0f }
                        dock.getChildAt(j).animate().translationX(tx).setDuration(160).start()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (e.actionMasked == MotionEvent.ACTION_CANCEL) to = i
                    v.animate().translationX((to - i) * sw).scaleX(1f).scaleY(1f).setDuration(160).withEndAction {
                        v.translationZ = 0f
                        if (to != i) {
                            val list = (0 until n).map { prefs.getString("dock$it", null) }.toMutableList()
                            val x = list.removeAt(i); list.add(to, x)
                            val ed = prefs.edit(); list.forEachIndexed { k, pk -> if (pk == null) ed.remove("dock$k") else ed.putString("dock$k", pk) }; ed.apply()
                            renderDock()
                        } else for (j in 0 until n) dock.getChildAt(j)?.animate()?.translationX(0f)?.setDuration(120)?.start()
                    }.start()
                }
            }
            true
        }
    }

    // ---------- dock ----------
    private fun renderDock() {
        wiggles.forEach { it.cancel() }; wiggles.clear()
        dock.removeAllViews(); dock.clipChildren = false
        val n = prefs.getInt("dockN", 4)
        val wDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
        val px = dp(minOf(40 + prefs.getInt("dockS", 20), ((wDp - 24) / n).toInt() - 4))
        for (i in 0 until n) {
            val pkg = prefs.getString("dock$i", null)
            val ok = pkg != null && icon(pkg) != null
            val slot = FrameLayout(this)
            val v: View = if (ok) ImageView(this).apply { setImageBitmap(IconFactory.get(this@MainActivity, pkg!!)) }
            else LText(this).apply {
                text = "+"; textSize = 26f; gravity = Gravity.CENTER; setTextColor(Color.argb(170, 255, 255, 255))
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(45, 255, 255, 255)) }
            }
            slot.addView(v, FrameLayout.LayoutParams(px, px, Gravity.CENTER))
            if (rearrange) {
                slot.setOnTouchListener(dragSlot(i, n))
                wiggles += ObjectAnimator.ofFloat(v, "rotation", -2.4f, 2.4f).apply {
                    duration = 120L + (i % 3) * 16L; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE
                    interpolator = LinearInterpolator(); startDelay = i * 23L; start()
                }
            } else {
                slot.pressable().setOnClickListener { if (ok) launch(pkg!!) else pickDock(i) }
                slot.hold { if (ok) dockAppMenu(i, pkg!!) else pickDock(i) }
            }
            dock.addView(slot, LinearLayout.LayoutParams(0, px + dp(12), 1f))
        }
    }

    private fun pickDock(slot: Int) = appPicker("Dock app", null, false, emptySet()) { prefs.edit().putString("dock$slot", it.first()).apply(); renderDock() }

    private fun setMode(pkg: String, m: Int) { prefs.edit().putInt("im_$pkg", m).apply(); iconChanged() }
    private fun iconChanged() { renderDock(); refreshDrawerList() }

    @Suppress("DEPRECATION")
    private fun pickImage(pkg: String) { pendingPkg = pkg; startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 9) }

    @Suppress("DEPRECATION")

    // ---------- helpers ----------
    private fun tryStart(vararg intents: Intent) { for (i in intents) { try { startActivity(i); return } catch (_: Exception) {} } }
    private fun updateBottom() {
        dock.setPadding(dp(12), dp(8), dp(12), navB + dp(14))
    }

    // ---------- UI ----------
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Tr.init(this, prefs) // Chinese or English
        IconTheme.syncNight(resources.configuration) // dark mode decides the icons when the icon style follows the system
        window.statusBarColor = Color.TRANSPARENT
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0x01000000)) // almost invisible, but a real window background: the window blur needs one
        window.navigationBarColor = Color.TRANSPARENT
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else @Suppress("DEPRECATION") { window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION }

        clockView = DepthClockView(this).apply {
            onHold = { onClock -> holdLonger { if (onClock) openClockWindow() else homeMenu() } }
            onTap = { which -> if (!floatOpen && !drawerOpen && which == 0) openClockApp() } // only the time opens an app: the clock
            onAlarm = { h, m -> setAlarm(h, m) }
        }
        battRing = BatteryRing(this).apply { contentDescription = "Battery" }
        battLabel = label("Battery")
        battValue = value().apply { textSize = 26f; text = "--%" }
        musicTitle = value().apply { textSize = 17f; text = "Nothing playing" }
        musicArtist = label("")
        musicArt = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true
            background = ColorDrawable(Color.argb(40, 255, 255, 255))
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(16).toFloat())
            }
        }
        playGlyph = GlyphView(this, 2, Color.BLACK)

        val gap = dp(8)
        val battCard = card(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(column(battLabel, battValue), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(battRing, LinearLayout.LayoutParams(dp(52), dp(52)))
        })
        // flashlight: the back of the battery card (same layout)
        flashRing = BtRing(this).apply { kind = 1; contentDescription = "Flashlight" }
        flashValue = value().apply { textSize = 26f; text = "Off" }
        val flashCard = card(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(column(label("Flashlight"), flashValue), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(flashRing, LinearLayout.LayoutParams(dp(52), dp(52)))
        }).apply { pressable().setOnClickListener { toggleTorch() } }
        // Do Not Disturb card (same layout as the others)
        dndRing = BtRing(this).apply { kind = 2; contentDescription = "Do Not Disturb" }
        dndValue = value().apply { textSize = 26f; text = "Off" }
        val dndRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(dndValue, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(dndRing, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(4) })
        }
        val dndCard = card(LinearLayout(this).apply {
                addView(FrameLayout(this@MainActivity).apply {
                        addView(label("Do Not Disturb").apply { textSize = 12f }, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
                        addView(dndRow, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
                    }, LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }).apply { setPadding(dp(14), dp(10), dp(8), dp(10)); pressable().setOnClickListener { toggleDnd() } }
        val battFlip = FlipCard(this, battCard, flashCard) { prefs.edit().putInt("flipA", it).apply() }
        battFlip.setFace(prefs.getInt("flipA", 0))
        // battery card keeps its full-width size; the Do Not Disturb card takes what is left, same height
        val battW = (resources.displayMetrics.widthPixels - dp(32) - gap) / 2
        val row = LinearLayout(this).apply {
            clipChildren = false // a turning card may poke out a little
            addView(battFlip, LinearLayout.LayoutParams(battW, MATCH_PARENT).apply { marginEnd = gap })
            addView(dndCard, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
        val prev = GlyphView(this, 0).pressable().apply { contentDescription = "Previous"; setOnClickListener { skip(false) } }
        val next = GlyphView(this, 1).pressable().apply { contentDescription = "Next"; setOnClickListener { skip(true) } }
        val play = playGlyph.pressable().apply {
            contentDescription = "Play or pause"
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
            setOnClickListener { onMusicTap() }
        }
        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(prev, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(play, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(14); marginEnd = dp(14) })
            addView(next, LinearLayout.LayoutParams(dp(40), dp(40)))
        }
        eq = EqView(this).apply { visibility = View.GONE }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(this@MainActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(musicTitle, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                    addView(eq, LinearLayout.LayoutParams(dp(22), dp(18)).apply { marginStart = dp(8) })
            })
            addView(musicArtist)
            addView(controls, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        val music = card(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(musicArt, LinearLayout.LayoutParams(dp(92), dp(92)).apply { marginEnd = dp(14) })
                addView(textCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }).apply {
            pressable().setOnClickListener { onMusicCard() }
            hold { chooseMusicApps() }
        }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false; clipToPadding = false
            setPadding(dp(16), 0, dp(16 + gut), 0)
            addView(row)
            addView(music, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = gap })
        }
        dock = LinearLayout(this)
        bottomStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            addView(panel)
            addView(dock)
        }

        homeLayer = FrameLayout(this).apply {
            clipChildren = false
            addView(clockView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(bottomStack, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        }
        val root = FrameLayout(this).apply {
            addView(homeLayer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            @Suppress("DEPRECATION")
            setOnApplyWindowInsetsListener { _, ins ->
                clockView.topInset = ins.systemWindowInsetTop
                topB = ins.systemWindowInsetTop
                navB = if (Build.VERSION.SDK_INT >= 30) ins.getInsets(WindowInsets.Type.systemBars()).bottom else ins.stableInsetBottom
                imeB = if (Build.VERSION.SDK_INT >= 30) ins.getInsets(WindowInsets.Type.ime()).bottom else (if (ins.systemWindowInsetBottom > navB) ins.systemWindowInsetBottom else 0)
                updateBottom()
                onInsetsForDrawer()
                ins
            }
        }
        buildDrawer(root)
        setContentView(root)
        if (!prefs.getBoolean("feelV2", false)) prefs.edit().putInt("bendP", prefs.getInt("bendP", 70) / 2).putBoolean("feelV2", true).apply() // bend range doubled: keep the same feel
        if (!prefs.getBoolean("clockV3", false)) { // new ruler scale: keep the clock's current size
            val old = 0.4f + prefs.getInt("sizeP", 67) * 0.009f
            prefs.edit().putInt("sizeP", Math.round(old / 0.03f).coerceIn(5, 100)).putInt("pxP", prefs.getInt("pxP", 50).coerceIn(5, 100)).putInt("pyP", prefs.getInt("pyP", 32).coerceIn(5, 100)).putBoolean("clockV3", true).apply()
        }
        if (!prefs.getBoolean("clockV2", false)) prefs.edit().putInt("pxP", 50).putInt("pyP", 32).putBoolean("clockV2", true).apply() // sliders now mean the clock's centre
        torchId = findTorch()
        applyClock(); renderDock()
        initHomeList()
        IconFactory.prewarm(this, 1500) { IconFactory.warm(this) }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (res != RESULT_OK) return
        val uri = data?.data ?: return
        if (req == 10) { writeBackup(uri); return }
        if (req == 11) { restoreBackup(uri); return }
        if (req == 9) {
            val pkg = pendingPkg
            Thread {
                try {
                    val b = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 4 }) } ?: return@Thread
                    val side = minOf(b.width, b.height)
                    val sq = Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
                    val out = Bitmap.createScaledBitmap(sq, 256, 256, true)
                    File(filesDir, "icon_$pkg.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    runOnUiThread { setMode(pkg, 3) }
                } catch (_: Exception) {}
            }.start()
        }
    }


    // ---------- app drawer: A-Z strip, live full list, blur, search ----------
    // ---------- Chinese app names are grouped and sorted by their pinyin ----------
    private val pinyinCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val hanLatin: android.icu.text.Transliterator? by lazy {
        try { android.icu.text.Transliterator.getInstance("Han-Latin; Latin-ASCII") } catch (_: Exception) { null }
    }

    /** The name with its Chinese characters turned into pinyin, e.g. "wei xin"; other text is left alone. */
    private fun pinyinOf(s: String): String {
        if (s.none { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }) return s
        pinyinCache[s]?.let { return it }
        val r = synchronized(pinyinCache) { try { hanLatin?.transliterate(s) ?: s } catch (_: Exception) { s } }
        pinyinCache[s] = r
        return r
    }

    private fun letterOf(label: String): String {
        val n = java.text.Normalizer.normalize(pinyinOf(label.trim()), java.text.Normalizer.Form.NFD)
        val ch = n.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: return "#"
        return if (ch in 'A'..'Z') ch.toString() else "#"
    }

    /** Rebuilds the drawer data from the cached app list (renames and hidden apps applied). Cheap: no system queries. */
    private fun loadDrawerData() {
        allApps = allApps.map { A(prefs.getString("ren_${it.pkg}", null)?.takeIf { s -> s.isNotBlank() } ?: origLabels[it.pkg] ?: it.label, it.pkg) }.sortedBy { pinyinOf(it.label).lowercase() }
        val hid = hiddenSet()
        drawerApps = allApps.filter { it.pkg !in hid }
        drawerApps = (drawerApps + shortcutApps).sortedBy { pinyinOf(it.label).lowercase() }
        if (!prefs.getBoolean("seenInit", false)) { // first run: everything already installed counts as seen
            prefs.edit().putStringSet("seen", allApps.map { it.pkg }.toSet()).putBoolean("seenInit", true).apply(); newApps = emptySet()
        } else {
            val seen = prefs.getStringSet("seen", emptySet()) ?: emptySet()
            newApps = drawerApps.map { it.pkg }.filter { it !in seen }.toSet()
        }
        groups = drawerApps.groupBy { letterOf(it.label) }.toSortedMap(compareBy<String> { if (it == "#") "\uFFFF" else it })
        keys = groups.keys.filter { it != "#" }
        if (keys != lastKeys) { lastKeys = keys; strip.labels = keys; layoutStrip() }
        listBuilt = false
        refreshDrawerList()
    }

    /** Rebuilds the open list (after an icon or app change) and keeps the scroll position. */
    private fun refreshDrawerList() {
        if (!::strip.isInitialized) return
        listBuilt = false
        if (floatOpen && heldRow != null) { ((heldRow as? android.view.ViewGroup)?.getChildAt(0) as? ImageView)?.setImageBitmap((if (PwaShortcuts.isKey(heldPkg)) PwaShortcuts.icon(this, heldPkg) else IconFactory.get(this, heldPkg))); return }
        renderHomeList()
        if (!drawerOpen || contentMode != 0) return
        val y = drawerScroll.scrollY
        buildList(if (searching) searchEdit.text.toString() else null)
        drawerScroll.post { drawerScroll.scrollTo(0, y) }
    }

    private fun layoutStrip() {
        if (!::strip.isInitialized || !::panel.isInitialized) return
        if (homeList()) { // no cards or dock: the letter strip has its own up / down ruler (50 = level with the first app at the default Icons top)
            val hh = rootFl.height
            val n = strip.labels.size
            val yR = prefs.getInt("hlStripY", 50)
            val anchor = if (homeAnchorY > 0) homeAnchorY else (hh * 0.35f).toInt()
            val key = ((((hh * 31 + navB) * 31 + n) * 31 + anchor) * 31 + topB) * 31 + yR
            if (hh > 0 && n > 0 && key != homeRegionKey) {
                homeRegionKey = key
                val ih = 17f * resources.displayMetrics.density
                val maxB = (hh - navB - dp(70)).toFloat()
                val minTop = topB + dp(8).toFloat()
                val centre = anchor + (yR - 50) * dp(6).toFloat() // the middle of the first letter
                val bottom = maxOf(minOf(centre - ih / 2 + ih * n, maxB), minTop + ih * n)
                strip.setRegion(bottom - ih * n, bottom)
            }
            return
        }
        if (panel.height == 0) return
        val a = IntArray(2); val b = IntArray(2)
        panel.getLocationInWindow(a); (strip.parent as View).getLocationInWindow(b)
        strip.setRegion(topB + dp(130).toFloat(), (a[1] - b[1] + panel.height - dp(78)).toFloat())
    }

    private fun onInsetsForDrawer() {
        if (!::fab.isInitialized) return
        if (homeNavSeen != navB) { homeNavSeen = navB; renderHomeList() }
        (fab.layoutParams as FrameLayout.LayoutParams).bottomMargin = navB + dp(36)
        drawerScroll.setPadding(dp(45), topB + dp(28), dp(76), if (searching && searchDirty) dp(8) else dp(112))
        if (searching) {
            drawerList.setPadding(0, 0, 0, maxOf(imeB, navB))
            if (imeB > 0) imeSeen = true else if (imeSeen) closeSearch()
        }
        if (floatOpen && floatIme) floatWin?.let {
            (it.layoutParams as FrameLayout.LayoutParams).bottomMargin = maxOf(imeB, navB) + dp(14); it.requestLayout()
            floatContent?.let { c -> // with the keyboard up, the window shrinks to fit the space that is left
                val avail = resources.displayMetrics.heightPixels - maxOf(imeB, navB) - dp(14) - topB - dp(24) - dp(96)
                (c.layoutParams as LinearLayout.LayoutParams).height = minOf(floatContentH, avail).coerceAtLeast(dp(160)); c.requestLayout()
            }
        }
        layoutStrip()
    }

    private fun setHomeFx(f: Float) {
        // Home menu > Drawer background: Blur and Transparency of the dark layer behind the open drawer
        val dim = (1f - prefs.getInt("drTrans", 40) / 100f).coerceIn(0f, 0.95f)
        scrim.alpha = f * dim
        scrim.visibility = if (f > 0.01f && dim > 0.005f) View.VISIBLE else View.GONE
        if (Build.VERSION.SDK_INT >= 31) {
            val b = (prefs.getInt("drBlur", 55) - 1) / 99f * f
            val r = b * 60f
            val fx = if (r > 0.5f) RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP) else null
            homeLayer.setRenderEffect(fx) // one container, so there are no inner edges
            // the wallpaper is behind our window: only the system's window blur can blur it (and only if the phone has it switched on)
            window.setBackgroundBlurRadius(if (b > 0.005f && windowManager.isCrossWindowBlurEnabled) (b * 150f).toInt() else 0)
        }
    }

    private fun animateFx(to: Float) {
        fxAnim?.cancel()
        fxAnim = ValueAnimator.ofFloat(curFx, to).apply {
            duration = 160
            addUpdateListener { curFx = it.animatedValue as Float; setHomeFx(curFx) }
            start()
        }
    }

    private fun dockApps(): List<A> = (0 until prefs.getInt("dockN", 4)).mapNotNull { i ->
        val p = prefs.getString("dock$i", null) ?: return@mapNotNull null
        try { packageManager.getApplicationInfo(p, 0); A(labelOf(p), p) } catch (_: Exception) { null }
    }

    private fun menuEntries(): List<Pair<String, () -> Unit>> = listOf(
        "Icon style" to { iconStyle() }, "Dock" to { dockSettings() }
    )

    private fun shadowed(t: TextView) = t.apply { setShadowLayer(dpf(4f), 0f, 0f, 0xB0000000.toInt()) }

    private fun emptyNote(t: String) = LText(this).apply { text = t; textSize = 16f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(0, dp(24), 0, 0) }

    private fun headerView(s: String) = shadowed(LText(this)).apply {
        text = s; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); setPadding(0, dp(14), 0, dp(4))
    }

    private fun appRow(a: A, async: Boolean): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(5), 0, dp(5))
        val iv = BadgeIconView(this@MainActivity).apply { tag = a.pkg; count = badgeOf(a.pkg) }
        if (PwaShortcuts.isKey(a.pkg)) iv.setImageBitmap(PwaShortcuts.icon(this@MainActivity, a.pkg))
        else if (async) IconFactory.load(this@MainActivity, a.pkg) { b -> if (iv.tag == a.pkg) iv.setImageBitmap(b) }
        else iv.setImageBitmap(IconFactory.get(this@MainActivity, a.pkg))
        addView(iv, LinearLayout.LayoutParams(dp(46), dp(46)))
        val isNew = a.pkg in newApps
        addView(shadowed(LText(this@MainActivity)).apply {
                text = a.label; textSize = 18f; setTextColor(Color.WHITE); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                if (isNew) { // small dot after the name until you first open the app
                    compoundDrawablePadding = dp(10)
                    setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE); setSize(dp(7), dp(7)) }, null)
                }
            }, if (isNew) LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(18) } else LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(18) })
        setOnClickListener { closeDrawer(); launch(a.pkg) }
        setOnLongClickListener { appMenu(a, this); true }
    }

    private fun menuRow(label: String, action: () -> Unit): View = shadowed(LText(this)).apply {
        text = label; textSize = 20f; setTextColor(Color.WHITE); setPadding(0, dp(12), 0, dp(12))
        setOnClickListener { closeDrawer(); action() }
    }

    /** Full alphabetical list (or search results). */
    private fun buildList(filter: String?) {
        contentMode = 0
        drawerCol.removeAllViews(); heads.clear()
        if (filter.isNullOrEmpty()) {
            if (!searching) drawerCol.addView(topSpacer())
            for ((k, list) in groups) {
                val h = headerView(k); heads[k] = h; drawerCol.addView(h)
                list.forEach { drawerCol.addView(appRow(it, false)) }
            }
            listBuilt = true
        } else {
            val q = filter.lowercase()
            val res = drawerApps.filter { it.label.lowercase().contains(q) || pinyinOf(it.label).lowercase().replace(" ", "").contains(q) }
            val calc = Calc.eval(filter)
            if (calc != null) drawerCol.addView(calcRow(calc))
            else if (res.isEmpty()) drawerCol.addView(emptyNote("No apps found"))
            res.forEach { drawerCol.addView(appRow(it, false)) }
            listBuilt = false
        }
    }

    private fun copyText(t: String) {
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("result", t))
        Toast.makeText(this, Tr.t("Copied $t"), Toast.LENGTH_SHORT).show()
    }

    private fun calcRow(res: String): View = column(
        shadowed(LText(this)).apply { text = "= $res"; textSize = 30f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
        shadowed(LText(this)).apply { text = "Tap to copy"; textSize = 13f; setTextColor(Color.argb(150, 255, 255, 255)) }
    ).apply { setPadding(0, dp(10), 0, dp(14)); setOnClickListener { copyText(res) } }

    /** The drawer list (and its letter preview block) start this much higher than the old 20% / 30% spots: about two app rows (2 x 56 dp). */
    private fun drawerLift() = dp(112)

    private fun baseSpacer() = ((resources.displayMetrics.heightPixels * 0.2f).toInt() - drawerLift()).coerceAtLeast(0)

    private fun topSpacer() = View(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, baseSpacer()) }.also { spacerView = it }

    private fun showMenu() {
        contentMode = 2; listBuilt = false
        drawerCol.removeAllViews(); heads.clear()
        drawerCol.addView(topSpacer())
        val h = headerView("Lite Home"); heads["°"] = h; drawerCol.addView(h)
        menuEntries().forEach { drawerCol.addView(menuRow(it.first, it.second)) }
    }

    /** The small block shown on the left while a finger is on the strip: every app of that letter, nothing cut off. */
    private fun showDrag(i: Int) {
        val key = keys.getOrNull(i) ?: return
        dragBlock.removeAllViews()
        val rows: Int
        when (key) {
            "°" -> { dragBlock.addView(headerView("Lite Home")); val l = menuEntries(); l.forEach { dragBlock.addView(menuRow(it.first) {}) }; rows = l.size }
            else -> { dragBlock.addView(headerView(key)); val l = groups[key].orEmpty(); l.forEach { dragBlock.addView(appRow(it, false)) }; rows = l.size }
        }
        val h = resources.displayMetrics.heightPixels
        val blockH = dp(44) + rows * dp(56)
        // the header of the block sits level with the letter A of the strip: where the thumb is, and it follows "Letters up / down"
        val ai = keys.indexOf("A").let { if (it >= 0) it else keys.indexOfFirst { k -> k != "°" } }.coerceAtLeast(0)
        val aMid = strip.rowCenter(ai)
        val level = if (aMid > 0f) (aMid - dp(22)).toInt() else (h * 0.30f).toInt() - drawerLift()
        blockTop = minOf(level, h - navB - dp(24) - blockH).coerceAtLeast(topB + dp(16))
        // (a header near the end of the list cannot scroll up to this level by itself: alignAndShow adds room below the list for it)
        (dragBlock.layoutParams as FrameLayout.LayoutParams).topMargin = blockTop
        dragBlock.requestLayout()
    }

    /** Moves the list so the chosen header sits exactly where the small block's header was, then fades the list in under the block. */
    private fun alignAndShow(key: String) {
        val h = heads[key]
        // the list cannot scroll above its start: if the block now sits lower than that header can reach, the space above the list grows to make room
        val sp = spacerView
        if (h != null && sp != null && sp.parent === drawerCol && h.height > 0) {
            val want = maxOf(baseSpacer(), blockTop - drawerScroll.paddingTop - (h.top - sp.height))
            if (want != sp.height) { sp.layoutParams.height = want; sp.requestLayout() }
        }
        // and the same below the list: the last letters (X, Y, Z) can only scroll up to the block's level if there is room under them
        if (h != null && h.height > 0 && drawerCol.height > 0) {
            val bsp = bottomSpacerView?.takeIf { it.parent === drawerCol }
            val below = drawerCol.height - h.top - (bsp?.height ?: 0)
            val need = maxOf(0, drawerScroll.height - drawerScroll.paddingBottom - blockTop - below)
            if (need > 0 && bsp == null) {
                val v = View(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, need) }
                bottomSpacerView = v; drawerCol.addView(v)
            } else if (bsp != null && bsp.height != need) { bsp.layoutParams.height = need; bsp.requestLayout() }
        }
        drawerList.animate().cancel()
        drawerList.visibility = View.VISIBLE
        val place = { if (h != null) drawerScroll.scrollTo(0, (drawerScroll.paddingTop + h.top - blockTop).coerceAtLeast(0)) }
        val fade = {
            // the block stays fully visible until the list is fully in, so nothing dips or blinks
            drawerList.animate().alpha(1f).setDuration(140).withEndAction { dragBlock.visibility = View.GONE }.start()
        }
        if (h != null && h.height > 0 && !drawerList.isLayoutRequested) { place(); fade(); return }
        drawerList.alpha = 0f
        drawerCol.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    drawerCol.viewTreeObserver.removeOnPreDrawListener(this)
                    place(); fade()
                    return true
                }
        })
        drawerList.requestLayout()
    }

    private fun showFab() {
        if (searching || contentMode != 0) { fab.visibility = View.GONE; return }
        fab.animate().cancel()
        fab.alpha = 0f; fab.scaleX = 0.85f; fab.scaleY = 0.85f; fab.visibility = View.VISIBLE
        fab.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(120).setDuration(200).start()
    }

    private fun hideFab() { fab.animate().cancel(); fab.visibility = View.GONE }

    // ---------- swipe up on the home screen opens the app drawer ----------
    private var swipeX = 0f
    private var swipeY = 0f
    private var swipeT = 0L
    private var swipeOk = false
    private var swipeDownOk = false

    /** Watches every touch without taking it from anyone. An upward swipe on the plain home screen opens the drawer. */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        val dm = resources.displayMetrics
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeX = e.rawX; swipeY = e.rawY; swipeT = e.eventTime
                swipeDownOk = drawerOpen && !floatOpen && !searching && drawerScroll.scrollY == 0 && e.rawX < dm.widthPixels - dp(64) && !(!strip.hidden && e.rawX < dp(40))
                swipeOk = !drawerOpen && !floatOpen && !searching && !rearrange &&
                (strip.hidden || e.rawX < dm.widthPixels - dp(64)) && !(!strip.hidden && e.rawX < dp(40)) && // the letter strip and its left mirror have their own touch
                !(prefs.getBoolean("alarmDrag", false) && prefs.getInt("homeClockSel", 0) == 1 && e.rawY < dm.heightPixels * 0.6f) // dragging the clock digits sets an alarm
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> { swipeOk = false; swipeDownOk = false }
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { holdDown = true; holdMoved = false; holdAt = e.eventTime; holdX = e.rawX; holdY = e.rawY }
            MotionEvent.ACTION_MOVE -> if (holdDown && !holdMoved && (Math.abs(e.rawX - holdX) > dp(12) || Math.abs(e.rawY - holdY) > dp(12))) holdMoved = true
            MotionEvent.ACTION_POINTER_DOWN -> holdMoved = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { holdDown = false; holdRun?.let { window.decorView.removeCallbacks(it) }; holdRun = null }
        }
        val handled = super.dispatchTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_UP && swipeOk) {
            swipeOk = false
            val dx = e.rawX - swipeX; val dy = e.rawY - swipeY
            if (!floatOpen && !drawerOpen && dy < -dp(56) && -dy > Math.abs(dx) * 1.5f && e.eventTime - swipeT < 800) openDrawerFromSwipe()
        }
        if (e.actionMasked == MotionEvent.ACTION_UP && swipeDownOk) {
            swipeDownOk = false
            val dx = e.rawX - swipeX; val dy = e.rawY - swipeY
            if (drawerOpen && !floatOpen && !searching && drawerScroll.scrollY == 0 && dy > dp(56) && dy > Math.abs(dx) * 1.5f && e.eventTime - swipeT < 800) closeDrawer()
        }
        return handled
    }

    /** The whole app list from the top (the letter strip opens it at one letter instead). */
    private fun openDrawerFromSwipe() {
        if (drawerOpen || floatOpen || searching || rearrange) return
        cancelRipple()
        hideFab()
        drawerOpen = true; wasOpen = false
        buildList(null)
        drawerScroll.scrollTo(0, 0)
        dragBlock.visibility = View.GONE
        drawerList.animate().cancel()
        drawerList.alpha = 0f; drawerList.visibility = View.VISIBLE
        playDrawerOpenAnim()
        animateFx(1f)
        showFab()
    }

    // ---------- drawer opening / closing animation (hold empty space -> Drawer animation) ----------
    private val animNames = listOf("Fade", "Slide", "Bounce", "Spring", "Cascade", "Zoom")
    private val closeNames = listOf("Off", "Fade", "Slide", "Pull", "Zoom")
    private var animRows = false // the Cascade style moved single rows, so they need a reset
    private var animClosing = false
    private var closeGen = 0
    private var animRunner: android.animation.ValueAnimator? = null

    private fun drawerAnimName() = animNames[prefs.getInt("drawerAnim", 2).coerceIn(0, animNames.size - 1)] + " / " +
    closeNames[prefs.getInt("drawerClose", 2).coerceIn(0, closeNames.size - 1)]

    /** A damped spring from 0 to 1 that starts at rest and overshoots 1 before it settles. */
    private fun springCurve(decay: Float, cycles: Float) = android.animation.TimeInterpolator { t ->
        if (t >= 1f) 1f else {
            val w = 2.0 * Math.PI * cycles
            (1.0 - Math.exp(-decay * t.toDouble()) * (Math.cos(w * t) + decay / w * Math.sin(w * t))).toFloat()
        }
    }

    /** Runs one animation. step() gets the eased value: 0 at the start, 1 at the end (springs go past 1 on the way). */
    private fun runAnim(ms: Float, ip: android.animation.TimeInterpolator, step: (Float) -> Unit) {
        animRunner?.cancel()
        val a = android.animation.ValueAnimator.ofFloat(0f, 1f)
        a.duration = ms.toLong(); a.interpolator = ip
        a.addUpdateListener { step(it.animatedValue as Float) }
        animRunner = a
        step(0f)
        a.start()
    }

    /** Stops the animation and puts everything it moved back where it belongs. */
    private fun resetOpenAnim() {
        animRunner?.cancel(); animRunner = null
        animClosing = false
        drawerCol.translationY = 0f
        drawerList.scaleX = 1f; drawerList.scaleY = 1f
        if (animRows) {
            animRows = false
            for (i in 0 until drawerCol.childCount) drawerCol.getChildAt(i).let { it.translationY = 0f; it.alpha = 1f }
        }
    }

    /** Plays the chosen opening style. The list is already visible with alpha 0 when this runs. */
    private fun playDrawerOpenAnim() {
        resetOpenAnim()
        val style = prefs.getInt("drawerAnim", 2).coerceIn(0, animNames.size - 1)
        val str = prefs.getInt("drawerAnimStr", 1).coerceIn(0, 2)
        val spd = floatArrayOf(0.4f, 0.7f, 1f, 1.5f)[prefs.getInt("drawerAnimSpd2", 2).coerceIn(0, 3)]
        val h = resources.displayMetrics.heightPixels.toFloat()
        // the list rises from `from` pixels below its place, easing with `ip`; the drawer fades in while it does
        fun rise(from: Float, ms: Float, ip: android.animation.TimeInterpolator) = runAnim(ms * spd, ip) { e ->
            drawerCol.translationY = from * (1f - e)
            drawerList.alpha = (e * 2.5f).coerceIn(0f, 1f)
        }
        when (style) {
            1 -> rise(h * floatArrayOf(0.10f, 0.16f, 0.24f)[str], 360f, DecelerateInterpolator(2f))
            2 -> rise(h * floatArrayOf(0.14f, 0.20f, 0.28f)[str], 700f, springCurve(5f, 1.3f))
            3 -> rise(h * floatArrayOf(0.09f, 0.13f, 0.19f)[str], 1050f, springCurve(4.6f, 2f))
            4 -> { // rows rise one after another (child 0 is the blank space on top)
                val dist = dpf(floatArrayOf(22f, 34f, 52f)[str])
                val gap = 28f * spd; val dur = 300f * spd
                val rows = (1 until minOf(drawerCol.childCount, 16)).map { drawerCol.getChildAt(it) }
                animRows = true
                drawerList.alpha = 1f
                val total = dur + gap * rows.size
                runAnim(total, android.view.animation.LinearInterpolator()) { f ->
                    rows.forEachIndexed { k, v ->
                        val p = ((f * total - k * gap) / dur).coerceIn(0f, 1f)
                        val e = 1f - (1f - p) * (1f - p) * (1f - p)
                        v.alpha = e; v.translationY = dist * (1f - e)
                    }
                }
            }
            5 -> {
                val s0 = floatArrayOf(0.95f, 0.9f, 0.82f)[str]
                runAnim(320f * spd, DecelerateInterpolator(2f)) { e ->
                    val s = s0 + (1f - s0) * e
                    drawerList.scaleX = s; drawerList.scaleY = s
                    drawerList.alpha = (e * 2f).coerceIn(0f, 1f)
                }
            }
            else -> runAnim(180f * spd, android.view.animation.LinearInterpolator()) { e -> drawerList.alpha = e }
        }
    }

    /** Plays the chosen closing style and returns true if it did: the list is then removed once the animation is over. */
    private fun playDrawerCloseAnim(): Boolean {
        if (animClosing) return true
        val style = prefs.getInt("drawerClose", 2).coerceIn(0, closeNames.size - 1)
        if (style == 0 || drawerList.visibility != View.VISIBLE || drawerList.alpha < 0.3f) return false
        val str = prefs.getInt("drawerAnimStr", 1).coerceIn(0, 2)
        val spd = floatArrayOf(0.4f, 0.7f, 1f, 1.5f)[prefs.getInt("drawerAnimSpd2", 2).coerceIn(0, 3)]
        val h = resources.displayMetrics.heightPixels.toFloat()
        val a0 = drawerList.alpha; val y0 = drawerCol.translationY; val s0 = drawerList.scaleX
        val ms: Float
        when (style) {
            1 -> {
                ms = 170f
                runAnim(ms * spd, android.view.animation.LinearInterpolator()) { e -> drawerList.alpha = a0 * (1f - e) }
            }
            2 -> { // slides down and away
                ms = 260f
                val by = h * floatArrayOf(0.12f, 0.20f, 0.32f)[str]
                runAnim(ms * spd, android.view.animation.AccelerateInterpolator(1.4f)) { e ->
                    drawerCol.translationY = y0 + (by - y0) * e
                    drawerList.alpha = a0 * (1f - e)
                }
            }
            3 -> { // pulls up a little first, then slides down (the opposite of Bounce)
                ms = 430f
                val by = h * 0.22f
                runAnim(ms * spd, android.view.animation.AnticipateInterpolator(floatArrayOf(1.4f, 2f, 3f)[str])) { e ->
                    drawerCol.translationY = y0 + (by - y0) * e
                    drawerList.alpha = a0 * (1f - e.coerceIn(0f, 1f))
                }
            }
            else -> {
                ms = 230f
                val to = floatArrayOf(0.97f, 0.93f, 0.86f)[str]
                runAnim(ms * spd, android.view.animation.AccelerateInterpolator(1.3f)) { e ->
                    val s = s0 + (to - s0) * e
                    drawerList.scaleX = s; drawerList.scaleY = s
                    drawerList.alpha = a0 * (1f - e)
                }
            }
        }
        animClosing = true
        val gen = ++closeGen
        // a timer, not the animator, finishes the job: it still runs when the app on top has already taken the screen
        rootFl.postDelayed({ if (!drawerOpen && gen == closeGen) finishDrawerClose() }, (ms * spd).toLong() + 40)
        return true
    }

    /** The list is gone: hide it, empty it and put every animated value back. */
    private fun finishDrawerClose() {
        drawerList.animate().cancel()
        resetOpenAnim()
        drawerList.visibility = View.GONE
        drawerList.alpha = 1f
        drawerCol.removeAllViews(); heads.clear(); listBuilt = false; contentMode = 0
    }

    private fun drawerAnimWindow() {
        val col = column()
        col.addView(label("Opening"))
        col.addView(chips(animNames, { prefs.getInt("drawerAnim", 2) }) { prefs.edit().putInt("drawerAnim", it).apply() })
        col.addView(label("Closing"))
        col.addView(chips(closeNames, { prefs.getInt("drawerClose", 2) }) { prefs.edit().putInt("drawerClose", it).apply() })
        col.addView(label("Strength"))
        col.addView(chips(listOf("Soft", "Normal", "Strong"), { prefs.getInt("drawerAnimStr", 1) }) { prefs.edit().putInt("drawerAnimStr", it).apply() })
        col.addView(label("Speed"))
        col.addView(chips(listOf("Turbo", "Fast", "Normal", "Slow"), { prefs.getInt("drawerAnimSpd2", 2) }) { prefs.edit().putInt("drawerAnimSpd2", it).apply() })
        col.addView(LText(this).apply {
                text = "Opening plays when you swipe up on the home screen; closing plays however the drawer closes. Strength is how far the list travels and how much it bounces; for Zoom it is how much it scales."
                textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), 0, dp(2), dp(4))
        })
        col.addView(LText(this).apply {
                text = "Try it (opens, then closes)"; textSize = 15f; setTextColor(Color.WHITE); setPadding(dp(2), dp(8), 0, dp(4))
                setOnClickListener {
                    closeFloat()
                    rootFl.postDelayed({ openDrawerFromSwipe() }, 420)
                    rootFl.postDelayed({ if (drawerOpen && !floatOpen && !searching) closeDrawer() }, 2100)
                }
        })
        showFloat(listOf("Drawer animation" to col), 440, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
    }

    private fun closeDrawer() {
        if (!::strip.isInitialized) return
        if (searching) closeSearch()
        drawerOpen = false
        drawerList.animate().cancel()
        val closing = playDrawerCloseAnim()
        dragBlock.animate().cancel(); dragBlock.visibility = View.GONE
        hideFab()
        if (!closing) finishDrawerClose()
        animateFx(0f)
    }

    private var pillAnim: ValueAnimator? = null

    /** The round button stretches into the search bar (and back): width, side and bottom margin animate together. */
    private fun morphPill(open: Boolean) {
        pillAnim?.cancel()
        val lp = searchPill.layoutParams as FrameLayout.LayoutParams
        val pw = (drawerList.width - dp(32)).coerceAtLeast(dp(120))
        val w0 = dp(56); val h0 = dp(56); val e0 = dp(40); val b0 = dp(36)
        val w1 = pw; val h1 = dp(52); val e1 = dp(16); val b1 = dp(12)
        searchPill.visibility = View.VISIBLE; searchPill.alpha = 1f
        pillAnim = ValueAnimator.ofFloat(if (open) 0f else 1f, if (open) 1f else 0f).apply {
            duration = if (open) 300 else 240
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener {
                val f = it.animatedValue as Float
                lp.width = (w0 + (w1 - w0) * f).toInt(); lp.height = (h0 + (h1 - h0) * f).toInt()
                lp.marginEnd = (e0 + (e1 - e0) * f).toInt(); lp.bottomMargin = (b0 + (b1 - b0) * f).toInt()
                searchPill.layoutParams = lp
                val c = ((f - 0.55f) / 0.45f).coerceIn(0f, 1f) // content fades in late, out early
                for (i in 0 until searchPill.childCount) searchPill.getChildAt(i).alpha = c
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: android.animation.Animator) { if (!open && !searching) searchPill.visibility = View.GONE }
            })
            start()
        }
    }

    private fun startSearch() {
        searching = true; imeSeen = false; searchDirty = false
        hideFab()
        strip.animate().cancel()
        strip.animate().alpha(0f).setDuration(150).withEndAction { if (searching) strip.visibility = View.INVISIBLE }.start()
        searchDim.visibility = View.VISIBLE; searchDim.animate().alpha(0.3f).setDuration(220).start()
        morphPill(true)
        (drawerScroll.layoutParams as FrameLayout.LayoutParams).bottomMargin = dp(76); drawerScroll.requestLayout()
        drawerList.setPadding(0, 0, 0, maxOf(imeB, navB))
        searchEdit.setText("")
        searchEdit.requestFocus()
        // the list stays exactly as it is until you type; the keyboard waits so the stretch animation runs smoothly
        searchEdit.postDelayed({ if (searching) getSystemService(InputMethodManager::class.java).showSoftInput(searchEdit, InputMethodManager.SHOW_IMPLICIT) }, 140)
    }

    private fun closeSearch() {
        if (!searching) return
        searching = false; imeSeen = false
        autoRun?.let { searchEdit.removeCallbacks(it) }; autoRun = null
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(searchEdit.windowToken, 0)
        searchEdit.setText("")
        morphPill(false)
        searchDim.animate().alpha(0f).setDuration(160).withEndAction { if (!searching) searchDim.visibility = View.GONE }.start()
        strip.visibility = View.VISIBLE; strip.animate().alpha(1f).setDuration(200).start()
        (drawerScroll.layoutParams as FrameLayout.LayoutParams).bottomMargin = 0; drawerScroll.requestLayout()
        drawerList.setPadding(0, 0, 0, 0)
        if (searchDirty) {
            drawerScroll.setPadding(dp(45), topB + dp(28), dp(76), dp(112))
            if (drawerOpen) { buildList(null); drawerScroll.post { drawerScroll.scrollTo(0, savedScroll) } }
        }
        searchDirty = false
        if (drawerOpen) showFab()
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun buildDrawer(root: FrameLayout) {
        rootFl = root
        val th = IconTheme.load(prefs)
        scrim = View(this).apply { setBackgroundColor(Color.BLACK); alpha = 0f; visibility = View.GONE }
        drawerCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        drawerScroll = FadeScrollView(this).apply {
            fadeTop = dpf(40f); fadeBottom = dpf(56f) // rows fade softly at the real edges instead of cutting off
            isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; clipToPadding = false
            setPadding(dp(45), dp(60), dp(76), dp(112))
            addView(drawerCol)
        }
        var downY = 0f
        drawerScroll.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) downY = e.y
            // closing by swiping down is detected in dispatchTouchEvent
            false
        }
        searchEdit = EditText(this).apply {
            hint = "Search apps"; setHintTextColor(Color.argb(130, 255, 255, 255)); setTextColor(Color.WHITE); textSize = 17f
            background = null; setSingleLine(); inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(dp(8), 0, dp(8), 0)
            addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        if (!searching) return
                        val q = s?.toString().orEmpty()
                        if (q.isEmpty() && !searchDirty) return
                        if (!searchDirty) { searchDirty = true; savedScroll = drawerScroll.scrollY; drawerScroll.setPadding(dp(45), topB + dp(28), dp(76), dp(8)) }
                        buildList(q); drawerScroll.scrollTo(0, 0) // results always start at the top, no blank space
                        autoRun?.let { removeCallbacks(it) }; autoRun = null
                        val ql = q.trim().lowercase()
                        if (prefs.getBoolean("autoOne", false) && ql.length >= 2 && Calc.eval(q) == null) {
                            val one = drawerApps.filter { it.label.lowercase().contains(ql) }
                            if (one.size == 1) { // waits a moment so fast typing never opens the wrong app
                                val r = Runnable { autoRun = null; if (searching && searchEdit.text.toString().trim().lowercase() == ql) { closeDrawer(); launch(one[0].pkg) } }
                                autoRun = r; postDelayed(r, 700)
                            }
                        }
                    }
            })
            setOnEditorActionListener { _, _, _ ->
                val q = text.toString().trim().lowercase()
                val calc = Calc.eval(text.toString())
                val m = if (q.isEmpty() || calc != null) null else drawerApps.firstOrNull { it.label.lowercase().contains(q) }
                if (calc != null) copyText(calc)
                else if (m != null) { closeDrawer(); launch(m.pkg) }
                true
            }
        }
        searchPill = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(18), 0, dp(14), 0); visibility = View.GONE
            background = GlassDrawable(dpf(26f), dpf(1.6f), true, th.rim, th.shine, false)
            addView(GlyphView(this@MainActivity, 8), LinearLayout.LayoutParams(dp(28), dp(28)))
            addView(searchEdit, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
        searchDim = View(this).apply { setBackgroundColor(Color.BLACK); alpha = 0f; visibility = View.GONE }
        dragBlock = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        drawerList = FrameLayout(this).apply {
            visibility = View.GONE; isClickable = true
            addView(drawerScroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(searchDim, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(searchPill, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(40), dp(36)) })
        }
        fab = FrameLayout(this).apply {
            visibility = View.GONE
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(240, 238, 238, 238)) }
            addView(GlyphView(this@MainActivity, 8, Color.BLACK), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            contentDescription = "Search apps"
            setOnClickListener { startSearch() }
        }
        strip = DrawerStrip(this).apply {
            contentDescription = "App letters"
            onStart = {
                wasOpen = drawerOpen
                if (searching) closeSearch()
                hideFab()
                cancelRipple()
                drawerOpen = true
                drawerList.animate().cancel(); resetOpenAnim()
                if (contentMode != 0 || !listBuilt) buildList(null) // built once here, icons come from memory
                if (wasOpen) drawerList.animate().alpha(0f).setDuration(100).start() else { drawerList.alpha = 0f; drawerList.visibility = View.VISIBLE }
                dragBlock.animate().cancel(); dragBlock.alpha = 1f; dragBlock.visibility = View.VISIBLE
                animateFx(1f)
            }
            onFocus = { showDrag(it) }
            onEnd = { i ->
                val key = keys.getOrNull(i)
                when {
                    key == null -> if (wasOpen) { dragBlock.visibility = View.GONE; drawerList.animate().alpha(1f).setDuration(120).start(); showFab() } else closeDrawer()
                    key == "°" -> { showMenu(); alignAndShow("°") } // the menu stays open, no search button
                    else -> { if (contentMode != 0 || !listBuilt) buildList(null); alignAndShow(key); showFab() }
                }
            }
        }
        strip.shadows = prefs.getBoolean("stripShadow", true)
        applyFeel()
        root.addView(scrim, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(drawerList, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(dragBlock, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
                topMargin = (resources.displayMetrics.heightPixels * 0.30f).toInt() - drawerLift(); marginStart = dp(45); marginEnd = dp(80)
        })
        root.addView(fab, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM or Gravity.END).apply { marginEnd = dp(40); bottomMargin = dp(36) })
        root.addView(strip, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        bottomStack.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layoutStrip(); if (floatOpen && floatAbove) updateFloatMargin() }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() { if (floatOpen) closeFloat() else if (searching) closeSearch() else if (drawerOpen) closeDrawer() } // a launcher never closes itself

    // ---------- lifecycle ----------
    private val tickRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = clockView.invalidate() }
    private val pkgRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { appsDirty = true; scheduleScan(true); renderDock() } }
    private val pwrRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { lastBatt?.let { showBattery(it) } } }
    private val battRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { i?.let { showBattery(it) } } }
    private val dndRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = showDnd() }
    private val torchCb = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == torchId) { torchOn = enabled; showTorch() } }
    }

    override fun onStart() {
        super.onStart()
        val t0 = android.os.SystemClock.elapsedRealtime()
        started = true
        registerReceiver(tickRx, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        clockView.invalidate()
        renderMusic() // last song shows instantly
        MediaListener.onChange = { runOnUiThread { refreshBadges() } }
        refreshBadges()
        scheduleScan() // background, and only when the cache is old or an app changed
        refreshShortcuts()
        prepareRipple()
        lastStartMs = android.os.SystemClock.elapsedRealtime() - t0
        val dv = window.decorView
        dv.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean { dv.viewTreeObserver.removeOnPreDrawListener(this); lastFrameMs = android.os.SystemClock.elapsedRealtime() - t0; return true }
        })
        dv.post { if (started && !lateRegistered) { lateRegistered = true; registerLate() } } // everything else waits until the first frame is out
    }

    // ---------- return-to-icon effect ----------
    // Apps close with the system's own animation, which a launcher cannot change. So when you come back, the launcher draws
    // its own: a dark window with the app's icon shrinks into that app's icon on the home list, or (an app that is not on
    // the home list) down to the home bar at the bottom centre, where it fades out.
    private var lastLaunchPkg: String? = null
    private var lastLaunchMs = 0L
    private var ghost: ReturnGhost? = null
    private var ghostAnim: ValueAnimator? = null
    private var ghostGo: Runnable? = null
    private var ghostPkg: String? = null
    private var ghostPending = false
    private val ghostFallback = Runnable { if (ghostPending) runGhost() }

    // ---------- which app you really came from ----------
    @Suppress("DEPRECATION")
    private fun usageAllowed(): Boolean = try {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        ops.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName) == android.app.AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }

    /**
     * The app you just left, read from the usage log (needs Usage access): the app that came to the front most recently, if that was after
     * this launcher was last in front. Launchers and system overlays are ignored. null when Usage access is off or nothing fits.
     */
    private fun appJustLeft(): String? {
        if (!usageAllowed()) return null
        return try {
            val um = getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
            val now = System.currentTimeMillis()
            val ev = um.queryEvents(now - 3 * 60 * 60_000L, now + 1000L)
            val e = android.app.usage.UsageEvents.Event()
            val skip = hashSetOf("android", "com.android.systemui", "com.android.permissioncontroller", "com.google.android.permissioncontroller", "com.android.intentresolver", "com.android.packageinstaller")
            for (ri in packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)) skip.add(ri.activityInfo.packageName)
            var app: String? = null
            var appAt = 0L
            var oursAt = 0L
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                if (e.eventType != android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) continue
                val p = e.packageName ?: continue
                if (p == packageName) { oursAt = e.timeStamp; continue }
                if (p in skip) continue
                app = p; appAt = e.timeStamp
            }
            if (app != null && appAt > oursAt) app else null // that app was in front more recently than this launcher was
        } catch (_: Exception) { null }
    }

    /** The icon of this app's row on the home list, if it is listed there. */
    private fun homeIconOf(pkg: String): View? {
        if (!::homeCol.isInitialized) return null
        for (i in 0 until homeCol.childCount) {
            val row = homeCol.getChildAt(i)
            if (row.tag == pkg && row is LinearLayout && row.childCount > 0) return row.getChildAt(0)
        }
        return null
    }

    /** onStart: if you came back from an app opened here, build the effect now and hide its home icon, so nothing flashes. */
    private fun prepareGhost() {
        val launched = lastLaunchPkg
        lastLaunchPkg = null
        if (!prefs.getBoolean("retGhost", true) || rearrange) return
        // with Usage access: the app you really just left (it may not be the one you opened from here: you may have switched apps);
        // without it: the last app opened from Lite Home, if that was a short while ago
        val pkg = if (usageAllowed()) appJustLeft()
                  else if (launched != null && android.os.SystemClock.elapsedRealtime() - lastLaunchMs <= 10 * 60_000L) launched else null
        if (pkg == null) return
        val bmp = try { if (PwaShortcuts.isKey(pkg)) PwaShortcuts.icon(this, pkg) else IconFactory.get(this, pkg) } catch (_: Exception) { return }
        val g = ReturnGhost(this).apply { icon = bmp; visibility = View.INVISIBLE }
        rootFl.addView(g, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        ghost = g; ghostPkg = pkg
        homeIconOf(pkg)?.alpha = 0f
        runGhost() // start at once: waiting for the window focus made it begin only after the desktop was already showing
    }

    /** The window really shows (or the fallback fired): the shrink starts after the same short pause as the fade. */
    private fun runGhost() {
        ghostPending = false
        window.decorView.removeCallbacks(ghostFallback)
        startGhost(0L) // no pause: the shrink starts the moment the home screen shows
    }

    /** After the delay the window shrinks into the icon (or the home bar). */
    private fun startGhost(delayMs: Long) {
        val g = ghost ?: return
        val go = Runnable {
            ghostGo = null
            val pkg = ghostPkg
            val w = rootFl.width.toFloat(); val h = rootFl.height.toFloat()
            if (pkg == null || w <= 0f || h <= 0f) { endGhost(); return@Runnable }
            g.fromRect = android.graphics.RectF(dpf(8f), topB + dpf(8f), w - dpf(8f), h - navB - dpf(8f))
            val iv = homeIconOf(pkg)
            if (iv != null && iv.width > 0) { // listed on the home screen: shrink into its icon
                iv.alpha = 0f
                val loc = IntArray(2); iv.getLocationInWindow(loc)
                g.toRect = android.graphics.RectF(loc[0].toFloat(), loc[1].toFloat(), (loc[0] + iv.width).toFloat(), (loc[1] + iv.height).toFloat())
                g.vanish = false; g.toRadius = iv.width * 0.3f
            } else { // a drawer app: back to the home bar at the bottom centre
                val s = dpf(32f); val cx = w / 2f; val cy = h - maxOf(navB / 2f, dpf(10f)) - dpf(6f)
                g.toRect = android.graphics.RectF(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f)
                g.vanish = true; g.toRadius = s * 0.3f
            }
            g.progress = 0f; g.visibility = View.VISIBLE
            ghostAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (g.vanish) 480L else 380L; interpolator = android.view.animation.PathInterpolator(0.25f, 0f, 0.1f, 1f)
                addUpdateListener { g.progress = it.animatedValue as Float }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: android.animation.Animator) { finishGhost() }
                })
                start()
            }
        }
        ghostGo = go
        window.decorView.postDelayed(go, delayMs)
    }

    /** The window landed: the real icon takes over with a small pop. */
    private fun finishGhost() {
        val pkg = ghostPkg
        ghostAnim = null
        ghost?.let { rootFl.removeView(it) }; ghost = null; ghostPkg = null
        if (pkg == null) return
        homeIconOf(pkg)?.let { v ->
            v.alpha = 1f
            android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1.06f, 1f),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.06f, 1f)).apply {
                duration = 160; interpolator = android.view.animation.DecelerateInterpolator(); start()
            }
        }
    }

    /** Stops the effect at once and puts the icon back. */
    private fun endGhost() {
        ghostPending = false; window.decorView.removeCallbacks(ghostFallback)
        ghostGo?.let { window.decorView.removeCallbacks(it) }; ghostGo = null
        ghostAnim?.let { it.removeAllListeners(); it.cancel() }; ghostAnim = null
        ghost?.let { rootFl.removeView(it) }; ghost = null
        ghostPkg?.let { homeIconOf(it)?.alpha = 1f }; ghostPkg = null
    }

    // ---------- return-to-home ripple ----------
    // Uses ObjectAnimators on purpose: ViewPropertyAnimator keeps its start delay and duration on the view for every later fade.
    private var rippleItems: List<View> = emptyList()
    private val rippleAnims = ArrayList<android.animation.Animator>()
    private var pendingRipple = false
    private var rippleFallback: Runnable? = null

    private fun rippleList(): List<View> {
        val l = ArrayList<View>()
        for (i in 0 until panel.childCount) {
            val c = panel.getChildAt(i)
            if (c.visibility == View.GONE) continue
            if (c is LinearLayout && c.childCount > 1 && c.getChildAt(0) is FlipCard) for (k in 0 until c.childCount) l.add(c.getChildAt(k)) else l.add(c)
        }
        for (i in 0 until dock.childCount) l.add(dock.getChildAt(i))
        l.add(strip)
        return l
    }

    /** onStart: hide the pieces now, so there is no flash; they ripple in once the window really shows. */
    private fun prepareRipple() {
        cancelRipple()
        prepareGhost() // the shrink has its own switch: it does not depend on the fade-in
        if (!prefs.getBoolean("retAnim", true) || rearrange) return
        rippleItems = rippleList()
        rippleItems.forEach { it.alpha = 0f; it.scaleX = 0.9f; it.scaleY = 0.9f }
        clockView.digitAlpha = 0f
        pendingRipple = true
        val fb = Runnable { if (pendingRipple) runRipple() }
        rippleFallback = fb
        window.decorView.postDelayed(fb, 700) // in case window focus never reports
    }

    /** The clock fades up first, then the pieces pop in top to bottom, one after another (modelled on the reference recording). */
    private fun runRipple(fast: Boolean = false) {
        pendingRipple = false
        rippleFallback?.let { window.decorView.removeCallbacks(it) }; rippleFallback = null
        val base = if (fast) 140L else 0L // no pause: the fade starts the moment the home screen shows
        val ca = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = base; duration = 200; interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { clockView.digitAlpha = it.animatedValue as Float }
        }
        rippleAnims += ca; ca.start()
        rippleItems.forEachIndexed { i, v ->
            val an = android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
                android.animation.PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 0.9f, 1f),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.9f, 1f))
            an.startDelay = base + 40 + i * 14L; an.duration = 160L; an.interpolator = android.view.animation.DecelerateInterpolator(1.4f)
            rippleAnims += an; an.start()
        }
    }

    /** Stops the ripple and puts everything back to normal, before anything else fades these views. */
    private fun cancelRipple() {
        rippleFallback?.let { window.decorView.removeCallbacks(it) }; rippleFallback = null
        endGhost()
        rippleAnims.forEach { it.cancel() }; rippleAnims.clear()
        rippleItems.forEach { it.alpha = 1f; it.scaleX = 1f; it.scaleY = 1f }
        clockView.digitAlpha = 1f
        pendingRipple = false
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && pendingRipple) runRipple()
        if (hasFocus && ghostPending) runGhost()
    }

    private fun returnAnimWindow() {
        val col = column()
        col.addView(label("Fade in when coming back home"))
        col.addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("retAnim", true)) 0 else 1 }) { prefs.edit().putBoolean("retAnim", it == 0).apply() })
        col.addView(label("Shrink back into the app icon"))
        col.addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("retGhost", true)) 0 else 1 }) { prefs.edit().putBoolean("retGhost", it == 0).apply() })
        col.addView(LText(this).apply {
                text = "Each one works on its own. The shrink goes into the app's icon on the home screen, or down to the home bar for an app that is not listed there."
                textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), 0, dp(2), dp(6))
        })
        col.addView(LText(this).apply {
                text = if (usageAllowed()) "Usage access is on: the shrink goes to the app you really came from, even after you switched apps with the gesture."
                       else "After you switch apps with the gesture, the shrink would still go to the last app you opened from here. To make it go to the app you really came from, tap here and allow Usage access for Lite Home."
                textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), 0, dp(2), dp(6))
                if (!usageAllowed()) setOnClickListener {
                    try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, android.net.Uri.parse("package:$packageName"))) }
                    catch (_: Exception) { try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Exception) {} }
                }
        })
        showFloat(listOf("Return animation" to col), 420, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
    }

    private fun registerLate() {
        registerReceiver(battRx, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { showBattery(it) }
        registerReceiver(pwrRx, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        registerReceiver(pkgRx, IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addDataScheme("package") })
        registerReceiver(dndRx, IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED))
        try { getSystemService(CameraManager::class.java)?.registerTorchCallback(torchCb, null) } catch (_: Exception) {}
        showDnd()
        refreshMusic()
    }

    override fun onStop() {
        super.onStop()
        started = false
        cancelRipple()
        endRearrange()
        closeDrawer()
        closeFloat()
        try { unregisterReceiver(tickRx) } catch (_: Exception) {}
        if (lateRegistered) {
            lateRegistered = false
            for (r in arrayOf(battRx, pkgRx, pwrRx, dndRx)) try { unregisterReceiver(r) } catch (_: Exception) {}
            try { getSystemService(CameraManager::class.java)?.unregisterTorchCallback(torchCb) } catch (_: Exception) {}
        }
        MediaListener.onChange = null
        ctrl?.unregisterCallback(mediaCb); ctrl = null
        try { getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessionsCb) } catch (_: Exception) {}
    }

    /** Dark mode switched: when the icon style follows the system, the icons change with it. */
    override fun onConfigurationChanged(c: android.content.res.Configuration) {
        super.onConfigurationChanged(c)
        if (IconTheme.syncNight(c) && prefs.getInt("iconSource", 0) == 2) themeChanged()
    }

    override fun onNewIntent(i: Intent?) { super.onNewIntent(i); endRearrange(); closeDrawer(); closeFloat(); clockView.invalidate() }

    // ---------- battery ----------
    private fun showBattery(i: Intent) {
        val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val p = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / sc
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val ch = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        lastBatt = i
        val saver = getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        battValue.text = "$p%"; battLabel.text = if (saver) "Battery saver" else if (ch) "Charging" else "Battery"; battRing.set(p, ch)
    }

    /** Battery saver on/off. Android only lets an app flip it with WRITE_SECURE_SETTINGS (one adb command); otherwise open its settings page. */
    // ---------- flashlight card (back of the battery card) ----------
    private fun findTorch(): String? {
        val cm = getSystemService(CameraManager::class.java) ?: return null
        return try {
            cm.cameraIdList.firstOrNull { id ->
                val c = cm.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true && c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
        } catch (_: Exception) { null }
    }

    private fun showTorch() {
        flashValue.text = if (torchOn) "On" else "Off"
        flashRing.setOn(torchOn, torchOn != flashRing.isOn)
    }

    private fun toggleTorch() {
        val id = torchId
        if (id == null) { Toast.makeText(this, Tr.t("No flashlight found"), Toast.LENGTH_SHORT).show(); return }
        val want = !torchOn
        try {
            getSystemService(CameraManager::class.java).setTorchMode(id, want)
            torchOn = want; showTorch()
        } catch (_: Exception) { Toast.makeText(this, Tr.t("Flashlight is busy (camera in use)"), Toast.LENGTH_SHORT).show() }
    }

    // ---------- Do Not Disturb card ----------
    private fun dndOn(): Boolean {
        val f = getSystemService(NotificationManager::class.java)?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    private fun showDnd(on: Boolean = dndOn()) {
        if (!::dndRing.isInitialized) return
        dndValue.text = if (on) "On" else "Off"
        dndRing.setOn(on, on != dndRing.isOn)
    }

    private fun toggleDnd() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (!nm.isNotificationPolicyAccessGranted) {
            Toast.makeText(this, Tr.t("Allow Lite Home under Do Not Disturb access, then tap again"), Toast.LENGTH_LONG).show()
            try { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } catch (_: Exception) {}
            return
        }
        val want = !dndOn()
        try {
            nm.setInterruptionFilter(if (want) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
            showDnd(want)
        } catch (_: Exception) {}
        dndRing.postDelayed({ showDnd() }, 900) // settles to the real state
    }

    // ---------- backup and restore ----------
    private val skipKeys = setOf("lastTitle", "lastArtist", "lastPkg", "seen", "seenInit")

    private fun backupMenu() {
        fun item(t: String, a: () -> Unit) = LText(this).apply {
            text = t; textSize = 17f; setTextColor(Color.WHITE); setPadding(dp(4), dp(12), dp(4), dp(12)); setOnClickListener { closeFloat(); a() }
        }
        val col = column(
            LText(this).apply { text = "A backup holds your layout, clock, dock, icon style, hidden apps, names and your own icon images."; textSize = 13f; setTextColor(Color.argb(180, 255, 255, 255)); setPadding(dp(4), 0, dp(4), dp(8)) },
            item("Save backup file") { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE, "LiteHome-backup.zip"), 10) },
            item("Restore from backup file") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 11) }
        )
        showFloat(listOf("Backup & restore" to col), 210, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
    }

    private fun prefsJson(): JSONObject {
        val o = JSONObject()
        for ((k, v) in prefs.all) {
            if (k in skipKeys) continue
            val e = JSONObject()
            when (v) {
                is Boolean -> { e.put("t", "b"); e.put("v", v) }
                is Int -> { e.put("t", "i"); e.put("v", v) }
                is Long -> { e.put("t", "l"); e.put("v", v) }
                is Float -> { e.put("t", "f"); e.put("v", v.toDouble()) }
                is String -> { e.put("t", "s"); e.put("v", v) }
                is Set<*> -> { e.put("t", "ss"); e.put("v", JSONArray(v.map { it.toString() })) }
                else -> continue
            }
            o.put(k, e)
        }
        return o
    }

    private fun writeBackup(uri: Uri) {
        Thread {
            val ok = try {
                contentResolver.openOutputStream(uri)?.use { os ->
                    ZipOutputStream(os).use { z ->
                        z.putNextEntry(ZipEntry("prefs.json")); z.write(prefsJson().toString().toByteArray()); z.closeEntry()
                        filesDir.listFiles { f -> f.name.startsWith("icon_") && f.name.endsWith(".png") }?.forEach { f ->
                            z.putNextEntry(ZipEntry("icons/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
                        }
                    }
                } != null
            } catch (_: Exception) { false }
            runOnUiThread { Toast.makeText(this, if (ok) Tr.t("Backup saved") else Tr.t("Couldn't save the backup"), Toast.LENGTH_SHORT).show() }
        }.start()
    }

    private fun restoreBackup(uri: Uri) {
        Thread {
            var json: JSONObject? = null
            val ok = try {
                contentResolver.openInputStream(uri)?.use { ins ->
                    ZipInputStream(ins).use { z ->
                        var e = z.nextEntry
                        while (e != null) {
                            val n = File(e.name).name
                            when {
                                e.name == "prefs.json" -> json = JSONObject(String(z.readBytes()))
                                e.name.startsWith("icons/") && n.startsWith("icon_") && n.endsWith(".png") -> File(filesDir, n).outputStream().use { z.copyTo(it) }
                            }
                            z.closeEntry(); e = z.nextEntry
                        }
                    }
                }
                json != null
            } catch (_: Exception) { false }
            if (ok) {
                val o = json!!
                val ed = prefs.edit()
                for (k in prefs.all.keys.toList()) if (k !in skipKeys) ed.remove(k)
                for (k in o.keys()) {
                    if (k in skipKeys) continue
                    val e = o.getJSONObject(k)
                    when (e.getString("t")) {
                        "b" -> ed.putBoolean(k, e.getBoolean("v"))
                        "i" -> ed.putInt(k, e.getInt("v"))
                        "l" -> ed.putLong(k, e.getLong("v"))
                        "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                        "s" -> ed.putString(k, e.getString("v"))
                        "ss" -> { val a = e.getJSONArray("v"); ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                    }
                }
                ed.commit()
            }
            runOnUiThread {
                if (ok) { Toast.makeText(this, Tr.t("Backup restored"), Toast.LENGTH_SHORT).show(); recreate() }
                else Toast.makeText(this, Tr.t("That isn't a Lite Home backup"), Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    // ---------- music (remembers the last song) ----------
    private val mediaCb = object : MediaController.Callback() {
        override fun onMetadataChanged(m: MediaMetadata?) = renderMusic()
        override fun onPlaybackStateChanged(s: PlaybackState?) = renderMusic()
    }
    private val sessionsCb = MediaSessionManager.OnActiveSessionsChangedListener { bind(it) }

    private fun listenerEnabled() =
    Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true

    private fun chooseMusicApps() = appPicker("Music apps", "Pick none to allow any player", true, prefs.getStringSet("musicApps", emptySet())!!) {
        prefs.edit().putStringSet("musicApps", it).apply(); refreshMusic()
    }

    private fun refreshMusic() {
        if (!listenerEnabled()) {
            if (prefs.getString("lastTitle", null) == null) { musicTitle.text = "Enable music card"; musicArtist.text = "Tap to allow notification access" }
            return
        }
        try {
            val m = getSystemService(MediaSessionManager::class.java)
            m.addOnActiveSessionsChangedListener(sessionsCb, listenerName)
            bind(m.getActiveSessions(listenerName))
        } catch (_: SecurityException) {}
    }

    private fun bind(list: List<MediaController>?) {
        val allowed = prefs.getStringSet("musicApps", emptySet())!!
        ctrl?.unregisterCallback(mediaCb)
        ctrl = list?.firstOrNull { allowed.isEmpty() || it.packageName in allowed }
        ctrl?.registerCallback(mediaCb)
        renderMusic()
    }

    private fun renderMusic() {
        val md = ctrl?.metadata
        val t = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        val artFile = File(filesDir, "last_art.png")
        if (t != null) {
            val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
            val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            if (prefs.getString("lastTitle", null) != t || !artFile.exists()) {
                prefs.edit().putString("lastTitle", t).putString("lastArtist", artist).putString("lastPkg", ctrl?.packageName).apply()
                if (art != null) Thread { try { Bitmap.createScaledBitmap(art, 256, maxOf(1, 256 * art.height / art.width), true).let { b -> artFile.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } } catch (_: Exception) {} }.start()
                else artFile.delete()
            }
            musicTitle.text = t; musicArtist.text = artist
            if (art != null) musicArt.setImageBitmap(art) else musicArt.setImageDrawable(ctrl?.packageName?.let { icon(it) })
        } else {
            musicTitle.text = prefs.getString("lastTitle", null) ?: "Nothing playing"
            musicArtist.text = prefs.getString("lastArtist", "") ?: ""
            val last = if (artFile.exists()) BitmapFactory.decodeFile(artFile.path) else null
            if (last != null) musicArt.setImageBitmap(last) else musicArt.setImageDrawable(prefs.getString("lastPkg", null)?.let { icon(it) })
        }
        val playing = ctrl?.playbackState?.state == PlaybackState.STATE_PLAYING
        playGlyph.setKind(if (playing) 3 else 2)
        eq.visibility = if (t != null || prefs.getString("lastTitle", null) != null) View.VISIBLE else View.GONE
        eq.playing = playing
    }

    private fun mediaKey(code: Int) {
        val am = getSystemService(AudioManager::class.java)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun skip(forward: Boolean) {
        val c = ctrl
        if (c != null) { if (forward) c.transportControls.skipToNext() else c.transportControls.skipToPrevious() }
        else mediaKey(if (forward) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    private fun onMusicCard() {
        if (!listenerEnabled() && prefs.getString("lastPkg", null) == null) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            Toast.makeText(this, Tr.t("If it says the setting is unavailable: Settings > Apps > Lite Home > \u22EE > Allow restricted settings"), Toast.LENGTH_LONG).show()
            return
        }
        (ctrl?.packageName ?: prefs.getString("lastPkg", null))?.let { launch(it) }
    }

    private fun onMusicTap() {
        val c = ctrl
        if (c == null) { mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY); return } // only resumes if the player is still alive
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }
}
