package com.minimal.launcher

import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Receives "add to home screen" shortcut requests from other apps (Chrome, Maps, Activity Launcher, …).
 * MinimalSF has no icon grid, so accepted shortcuts are kept in a list that gestures can use
 * (gestures → pick action → saved shortcuts).
 */
class PinShortcutActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        Theme.init(this)
        super.onCreate(savedInstanceState)
        Theme.update(this)
        val la = getSystemService(LauncherApps::class.java)
        val request = try { la?.getPinItemRequest(intent) } catch (_: Exception) { null }
        val info = request?.shortcutInfo
        if (request == null || !request.isValid || request.requestType != LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT || info == null
            || info.id.any { it == '|' || it == '\n' }) {
            // Widgets aren't supported (no widget area on the home screen), and an id with "|" or a line
            // break would be read back as a different shortcut, or as several
            Toast.makeText(this, str(R.string.minimalsf_can_t_add_that), Toast.LENGTH_SHORT).show()
            finish(); return
        }

        val label = AppShortcuts.label(info)
        val appLabel = AppRepository.labelFor(this, info.`package`)
        // The name can be changed before saving; left empty, it keeps the one the app gave it
        MinimalDialog.textInput(this, title = str(R.string.save_shortcut), hint = label, prefill = label,
            message = str(R.string.from_n_nit_shows_up, appLabel),
            onSubmit = { typed ->
                if (request.isValid && request.accept()) {
                    // "|" separates the parts of a saved shortcut
                    val name = typed.ifEmpty { label }.replace('|', '/').replace('\n', ' ')
                    Prefs.addPinnedShortcut(this, "${info.`package`}|${info.id}|$name")
                    Toast.makeText(this, str(R.string.shortcut_saved), Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { finish() }
        )
    }
}
