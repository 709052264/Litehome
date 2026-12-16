package com.lite.launcher

import android.app.Activity
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast

/**
 * "Add to home screen" from a browser (this is how a web app gets pinned) ends up here, because Lite Home is the default launcher.
 * The shortcut is accepted at once and shows up in the app drawer next time you are home.
 */
class PinShortcutActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        try {
            val req = getSystemService(LauncherApps::class.java)?.getPinItemRequest(intent)
            if (req != null && req.isValid && req.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                val name = req.shortcutInfo?.let { PwaShortcuts.labelOf(it) } ?: ""
                if (req.accept()) Toast.makeText(this, Tr.t("Added $name to Lite Home"), Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {}
        finish()
    }
}
