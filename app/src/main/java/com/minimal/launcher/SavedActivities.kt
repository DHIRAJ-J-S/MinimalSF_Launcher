package com.minimal.launcher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Process
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Single screens of apps, added to all apps under a name the user picked (from MinimalSF Extended's
 * "show activities" list). They behave like apps: in search, with keywords, on gestures, can be hidden.
 * Kept in Prefs as "pkg/Class|name" lines.
 */
object SavedActivities {
    private const val PREFIX = "screen:"
    private val COMPONENT = Regex("^[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+$")

    fun key(component: String) = PREFIX + component

    /** [component] as "pkg/full.Class", or null if it isn't one. */
    fun clean(component: String?): String? = component?.takeIf { it.length <= 500 }
        ?.let { ComponentName.unflattenFromString(it)?.flattenToString() }?.takeIf { COMPONENT.matches(it) }

    /** Left out while the app is gone or frozen; they come back with it. */
    fun load(c: Context): List<AppInfo> = Prefs.savedActivities(c).mapNotNull { (component, name) ->
        val cn = clean(component)?.let { ComponentName.unflattenFromString(it) } ?: return@mapNotNull null
        val pm = c.packageManager
        val app = try { pm.getApplicationInfo(cn.packageName, 0) } catch (_: Exception) { null }
        if (app == null || !app.enabled) return@mapNotNull null
        // Not the activity's own icon: many are blank, or a thin glyph made for a settings list
        val icon = marked(c, pm.getApplicationIcon(app))
        AppInfo(name, cn.packageName, icon, cn, Process.myUserHandle(), key(component), otherProfile = false,
            canUninstall = false, isActivity = true)
    }

    /** The app's icon with a small arrow in the corner, so it isn't mistaken for the app itself. */
    private fun marked(c: Context, icon: Drawable): Drawable {
        val size = (48 * c.resources.displayMetrics.density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        icon.setBounds(0, 0, size, size)
        icon.draw(canvas)
        val r = size * 0.2f; val x = size - r; val y = size - r
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        canvas.drawCircle(x, y, r, paint)
        paint.color = Color.WHITE; paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = size * 0.03f
        canvas.drawCircle(x, y, r - paint.strokeWidth / 2, paint)
        paint.strokeWidth = size * 0.04f
        val a = r * 0.38f
        canvas.drawLines(floatArrayOf(x - a, y + a, x + a, y - a, x - a * 0.5f, y - a, x + a, y - a, x + a, y - a, x + a, y + a * 0.5f), paint)
        return BitmapDrawable(c.resources, bitmap)
    }

    /** Asks for a name, then adds [component], or renames it if it's already there. */
    fun askName(a: AppCompatActivity, component: String, suggested: String, title: Int, onDismiss: (() -> Unit)? = null) {
        val known = Prefs.savedActivities(a)[component]
        MinimalDialog.textInput(a, title = str(title), hint = suggested, prefill = known ?: suggested,
            message = component.substringAfterLast('.'), onDismiss = onDismiss) { typed ->
            Prefs.setSavedActivity(a, component, typed.ifEmpty { suggested })
            AppRepository.reload(a)
            if (known == null) Toast.makeText(a, str(R.string.added_to_all_apps), Toast.LENGTH_SHORT).show()
        }
    }
}

/** Opened by MinimalSF Extended to add one activity. Only apps signed with our key can (see the manifest). */
class AddActivityActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Theme.init(this)
        super.onCreate(savedInstanceState)
        Theme.update(this)
        val component = SavedActivities.clean(intent.getStringExtra("component"))
        if (component == null) { finish(); return }
        val label = intent.getStringExtra("label")?.trim()?.take(60).orEmpty()
        SavedActivities.askName(this, component, label.ifEmpty { component.substringAfterLast('.') },
            R.string.add_to_all_apps) { finish() }
    }
}
