package com.lite.launcher

import android.content.SharedPreferences
import android.graphics.Color

/**
 * One definition of the icon look. Every icon is built from this, and the cache key contains all of it,
 * so changing anything here makes the icons regenerate by themselves.
 */
data class IconTheme(
    val shape: Int,   // 0 circle, 1 squircle, 2 rounded
    val plate: Int,   // 0 black, 1 graphite, 2 midnight
    val tint: Int,    // 0 white, 1 cream, 2 grey
    val logoPct: Int, // longest side of the logo, percent of the icon
    val rim: Int,     // rim brightness 0..255
    val shine: Int,   // top shine brightness 0..255
    val source: Int = 0 // 0 Lite Home's own look, 1 each app's own system icon
) {
    val tintColor: Int
        get() = when (tint) { 1 -> 0xFFF2E9D8.toInt(); 2 -> 0xFFB9B9BF.toInt(); else -> Color.WHITE }

    val plateTop: Int
        get() = when (plate) { 1 -> 0xFF3A3A3F.toInt(); 2 -> 0xFF1B2236.toInt(); else -> 0xFF2A2A2D.toInt() }

    val plateBottom: Int
        get() = when (plate) { 1 -> 0xFF1C1C1F.toInt(); 2 -> 0xFF080B14.toInt(); else -> 0xFF0B0B0C.toInt() }

    fun key() = "e$ENGINE-s$shape-p$plate-t$tint-l$logoPct-r$rim-h$shine" + (if (source != 0) "-o$source" else "")

    companion object {
        /** Bump when the drawing code changes, so old cached icons are thrown away. */
        const val ENGINE = 4

        /** true while the phone is in dark mode (MainActivity keeps it up to date). */
        @Volatile var night = false

        /** Reads dark mode from a configuration. Returns true when it changed. */
        fun syncNight(c: android.content.res.Configuration): Boolean {
            val n = (c.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            val changed = n != night
            night = n
            return changed
        }

        /**
         * The plate (black) and the logo colour (cream) are fixed.
         * iconSource: 0 Lite Home, 1 System, 2 follow the system (System icons in light mode, Lite Home icons in dark mode).
         */
        fun load(p: SharedPreferences): IconTheme {
            val s = p.getInt("iconSource", 0)
            val source = if (s == 2) (if (night) 0 else 1) else s
            return IconTheme(p.getInt("iconShape", 1), 0, 1, 54, 150, 60, source)
        }
    }
}
