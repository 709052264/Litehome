package com.lite.launcher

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
