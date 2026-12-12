#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Lite Home patch: notification counts on app icons (home screen and drawer).

Run it from the repo root (the folder that contains `app/`):

    python3 patch_badges.py

- A small red badge with a number sits at the top right of an app's icon, on the home screen list and in the drawer
  (also in search results and the letter preview block). The number is how many notifications the app has showing.
  Ongoing ones (music players, downloads, VPN ...) are not counted; a stack counts its notifications, not its summary.
- It uses the same permission as the music card: Notification access. If it is off, Icon style shows a line to switch it on.
- Settings > Icon style: new "Notification count" On / Off (default On).
- New files: BadgeIconView.kt (the icon with its badge). MediaListener.kt now also counts notifications.

It does not depend on the other patches. Safe to run twice. If an anchor is not found it stops BEFORE writing anything.
"""
import pathlib
import sys

ROOT = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(".")
PKG = ROOT / "app/src/main/java/com/lite/launcher"


def locate(name, must_exist=True):
    p = PKG / name
    if p.exists() or not must_exist:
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
import android.widget.ImageView

/** An app icon that can carry a small round count badge at its top right: how many notifications the app has showing. */
class BadgeIconView(ctx: Context) : ImageView(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE5484D.toInt() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x99000000.toInt(); strokeWidth = 1.2f * d }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val box = RectF()

    /** 0 = no badge. */
    var count = 0
        set(v) { if (v != field) { field = v; invalidate() } }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        if (count <= 0 || width <= 0) return
        val label = if (count > 99) "99+" else count.toString()
        val h = (width * 0.38f).coerceIn(14f * d, 19f * d) // grows a little with the icon
        text.textSize = h * 0.64f
        val w = maxOf(h, text.measureText(label) + h * 0.55f)
        box.set(width - w - 1f * d, 1f * d, width - 1f * d, 1f * d + h)
        c.drawRoundRect(box, h / 2f, h / 2f, fill)
        c.drawRoundRect(box, h / 2f, h / 2f, ring)
        c.drawText(label, box.centerX(), box.centerY() - (text.ascent() + text.descent()) / 2f, text)
    }
}
'''
LISTENER_KT = r'''package com.lite.launcher

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Enabling it in Settings (Notification access) is what lets the music card read the active media session.
 * It also counts the notifications each app has showing, for the small number at the top right of app icons.
 */
class MediaListener : NotificationListenerService() {
    companion object {
        /** Notifications showing per app (package name), kept up to date while notification access is on. */
        @Volatile var counts: Map<String, Int> = emptyMap()

        /** Called whenever [counts] changed (on the main thread of the app, but do not rely on it). */
        @Volatile var onChange: (() -> Unit)? = null
    }

    override fun onListenerConnected() = recount()

    override fun onListenerDisconnected() {
        counts = emptyMap()
        onChange?.invoke()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = recount()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = recount()

    /** Ongoing notifications (players, downloads, VPN ...) are not counted. A stack counts its notifications, not its summary. */
    private fun recount() {
        val list = try { activeNotifications } catch (_: Exception) { null } ?: return
        val kids = HashMap<String, Int>()
        val sums = HashMap<String, Int>()
        val number = HashMap<String, Int>() // some apps set the number of unread items on the notification: that can be more than the notifications
        for (n in list) {
            if (n.isOngoing) continue
            val p = n.packageName
            val no = n.notification
            if ((no.flags and Notification.FLAG_GROUP_SUMMARY) != 0) sums[p] = 1 else kids[p] = (kids[p] ?: 0) + 1
            number[p] = maxOf(number[p] ?: 0, no.number)
        }
        val out = HashMap<String, Int>()
        for (p in kids.keys + sums.keys) out[p] = maxOf(kids[p] ?: 1, number[p] ?: 0)
        counts = out
        onChange?.invoke()
    }
}
'''

HELPERS = r'''    // ---------- notification counts on the icons ----------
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

'''


def patch_main():
    p = locate("MainActivity.kt")
    t, crlf = read(p)
    print("MainActivity.kt:")
    t = sub(t, "    private fun homeRow(a: A): View {\n", HELPERS + "    private fun homeRow(a: A): View {\n", "badge helpers")
    t = sub(t,
            '''            val iv = ImageView(this@MainActivity)
            if (PwaShortcuts.isKey(a.pkg)) iv.setImageBitmap(PwaShortcuts.icon(this@MainActivity, a.pkg))
            else iv.setImageBitmap(IconFactory.get(this@MainActivity, a.pkg))
            addView(iv, LinearLayout.LayoutParams(icon, icon))
''',
            '''            val iv = BadgeIconView(this@MainActivity)
            iv.count = badgeOf(a.pkg)
            if (PwaShortcuts.isKey(a.pkg)) iv.setImageBitmap(PwaShortcuts.icon(this@MainActivity, a.pkg))
            else iv.setImageBitmap(IconFactory.get(this@MainActivity, a.pkg))
            addView(iv, LinearLayout.LayoutParams(icon, icon))
''', "home rows: badge icon")
    t = sub(t,
            "        val iv = ImageView(this@MainActivity).apply { tag = a.pkg }\n",
            "        val iv = BadgeIconView(this@MainActivity).apply { tag = a.pkg; count = badgeOf(a.pkg) }\n",
            "drawer rows: badge icon")
    t = sub(t,
            "        renderMusic() // last song shows instantly\n",
            "        renderMusic() // last song shows instantly\n"
            "        MediaListener.onChange = { runOnUiThread { refreshBadges() } }\n"
            "        refreshBadges()\n",
            "onStart: follow the counts")
    t = sub(t,
            "        ctrl?.unregisterCallback(mediaCb); ctrl = null\n",
            "        MediaListener.onChange = null\n"
            "        ctrl?.unregisterCallback(mediaCb); ctrl = null\n",
            "onStop: stop following")
    t = sub(t,
            '        col.addView(label("Shape"))\n',
            '''        col.addView(label("Notification count"))
        col.addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("badges", true)) 0 else 1 }) { prefs.edit().putBoolean("badges", it == 0).apply(); refreshBadges() })
        col.addView(TextView(this).apply {
            text = if (listenerEnabled()) "A red number at the top right of an app's icon: how many notifications it has showing." else "Needs notification access (the same as the music card). Tap here to allow it."
            textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), 0, dp(2), dp(6))
            if (!listenerEnabled()) setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                Toast.makeText(this@MainActivity, "If it says the setting is unavailable: Settings > Apps > Lite Home > \\u22EE > Allow restricted settings", Toast.LENGTH_LONG).show()
            }
        })
        col.addView(label("Shape"))
''', "Icon style: notification count switch")
    t = sub(t,
            'showFloat(listOf("Icon style" to col), 340, ',
            'showFloat(listOf("Icon style" to col), 420, ',
            "Icon style window height")
    return p, t, crlf


def main():
    mp, mt, mcrlf = patch_main()
    bp = locate("BadgeIconView.kt", must_exist=False)
    lp = locate("MediaListener.kt")
    ltext, lcrlf = read(lp)
    if "counts" not in ltext and "class MediaListener : NotificationListenerService()" not in ltext:
        sys.exit("ERROR: MediaListener.kt does not look like the expected file. Nothing was written.")
    # everything was checked; only now write
    if bp.exists() and "class BadgeIconView" in bp.read_text(encoding="utf-8"):
        print("BadgeIconView.kt: already there")
    else:
        bp.write_text(BADGE_KT, encoding="utf-8")
        print("BadgeIconView.kt: created")
    if "val counts" in ltext or "var counts" in ltext:
        print("MediaListener.kt: already patched")
    else:
        write(lp, LISTENER_KT, lcrlf)
        print("MediaListener.kt: rewritten (now also counts notifications)")
    write(mp, mt, mcrlf)
    print("\nDone. Check with `git diff`, then commit and run the Build APK action.")
    print("Then: Lite Home menu > Icon style > Notification count. If it asks for notification access, tap it and allow it.")


if __name__ == "__main__":
    main()
