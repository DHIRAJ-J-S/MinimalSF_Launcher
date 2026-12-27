package com.minimal.launcher

import android.content.ComponentName
import android.graphics.drawable.Drawable
import android.os.UserHandle

data class AppInfo(
    val label: String,
    val packageName: String,
    val icon: Drawable,
    val component: ComponentName,
    val user: UserHandle,
    // Identifies this icon in saved settings (keywords, hidden apps, gestures). It's the package name
    // for an app's main icon, so settings saved before apps could have several icons still match.
    val key: String,
    val otherProfile: Boolean,
    val canUninstall: Boolean,
    // Set for an app shortcut shown in search ("new chat · whatsapp"): its id, and the part of the label
    // that search matches on (the shortcut's own name, not the app's)
    val shortcutId: String? = null,
    val matchLabel: String = label,
    // A single screen of an app, added under its own name (see SavedActivities)
    val isActivity: Boolean = false
) {
    // As search compares it, worked out once so search doesn't allocate per keystroke
    val searchLabel: String = SearchText.fold(matchLabel)
    val compactLabel: String = SearchText.compact(searchLabel)
    val isShortcut get() = shortcutId != null
}
