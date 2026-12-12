#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Lite Home patch: music players no longer show a notification count  (run AFTER patch_badges.py)

Run it from the repo root (the folder that contains `app/`):

    python3 patch_badge_filter.py

The playback notification of a music app was counted as "1 new notification" the whole time it played. Counted before: every
notification except ones flagged "ongoing". Now these are left out too, because they are not "something new for you":
  - notifications flagged ongoing, un-swipeable (no-clear) or part of a foreground service,
  - categories transport / service / progress / navigation,
  - media-player notifications (they carry a media session or use the MediaStyle template),
  - a notification without a category from an app that has a media session right now (a player's own controls).
Real notifications (messages, mail, promos ...) from the same app still count.

Only MediaListener.kt changes. Safe to run twice.
"""
import pathlib
import sys

ROOT = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(".")
PKG = ROOT / "app/src/main/java/com/lite/launcher"

NEW = r'''package com.lite.launcher

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.session.MediaSessionManager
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

    /** Apps that have a media session right now (a player, playing or paused). */
    private fun playerPackages(): Set<String> = try {
        val m = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        m.getActiveSessions(ComponentName(this, MediaListener::class.java)).map { it.packageName }.toSet()
    } catch (_: Exception) { emptySet() }

    /** Notifications that are not "something new for you": players, downloads, navigation, foreground services, ones you cannot swipe away ... */
    private fun isBackground(n: StatusBarNotification): Boolean {
        val no = n.notification
        if (n.isOngoing || (no.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR or Notification.FLAG_FOREGROUND_SERVICE)) != 0) return true
        val cat = no.category
        if (cat == "transport" || cat == "service" || cat == "progress" || cat == "navigation") return true
        val ex = no.extras
        if (ex != null) {
            if (ex.containsKey(Notification.EXTRA_MEDIA_SESSION)) return true // the playback controls of a media player
            if ((ex.getString(Notification.EXTRA_TEMPLATE) ?: "").contains("MediaStyle")) return true
        }
        return false
    }

    /** A stack counts its notifications, not its summary. Background notifications (see above) are not counted. */
    private fun recount() {
        val list = try { activeNotifications } catch (_: Exception) { null } ?: return
        val players = playerPackages()
        val kids = HashMap<String, Int>()
        val sums = HashMap<String, Int>()
        val number = HashMap<String, Int>() // some apps set the number of unread items on the notification: that can be more than the notifications
        for (n in list) {
            if (isBackground(n)) continue
            val p = n.packageName
            val no = n.notification
            if (p in players && no.category == null) continue // a player's own notification without a category: its playback controls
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


def main():
    p = PKG / "MediaListener.kt"
    if not p.exists():
        hits = [h for h in ROOT.rglob("MediaListener.kt") if "launcher" in str(h)]
        if not hits:
            sys.exit(f"ERROR: MediaListener.kt not found under {ROOT.resolve()} - run this from the repo root.")
        p = hits[0]
    raw = p.read_bytes().decode("utf-8")
    crlf = "\r\n" in raw
    text = raw.replace("\r\n", "\n")
    if "isBackground" in text:
        print("MediaListener.kt: already patched")
        return
    if "var counts" not in text:
        sys.exit("ERROR: run patch_badges.py first (MediaListener.kt has no notification counting yet). Nothing was written.")
    out = NEW.replace("\n", "\r\n") if crlf else NEW
    p.write_bytes(out.encode("utf-8"))
    print("MediaListener.kt: rewritten with the stricter filter")
    print("\nDone. Check with `git diff`, then commit and run the Build APK action.")


if __name__ == "__main__":
    main()
