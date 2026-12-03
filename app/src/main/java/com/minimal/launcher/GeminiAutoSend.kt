package com.minimal.launcher

import android.content.Context
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One-shot flag set when MinimalSF has just opened a Gemini query. Written with
 * [android.content.SharedPreferences.Editor.commit] (and a process-local copy) so
 * the accessibility service can read it immediately.
 *
 * [sent] is set with compareAndSet immediately before the single send press, so a
 * later window event cannot press send again.
 *
 * The window is long enough for Gemini (and the accessibility service) to come up
 * after a fresh unlock; the service also polls while armed and does not press send
 * until the composer actually holds the query.
 */
object GeminiAutoSend {
    private const val PREFS = "gemini_auto_send"
    private const val KEY_AT = "armed_at"
    private const val KEY_QUERY = "query"
    const val WINDOW_MS = 15_000L

    @Volatile private var memAt = 0L
    @Volatile private var memQuery: String? = null

    /** True once this arming has already pressed send (or started the one allowed gesture). */
    val sent = AtomicBoolean(false)

    fun arm(c: Context, query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val at = System.currentTimeMillis()
        memAt = at
        memQuery = q
        sent.set(false)
        val ok = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_AT, at)
            .putString(KEY_QUERY, q)
            .commit()
        DebugLog.add("gemini", "arm ok=$ok q='$q' window=${WINDOW_MS}ms sent=false")
        // Kick the service immediately so we do not wait on a window event (often delayed after unlock).
        LockAccessibilityService.instance?.onArmed()
    }

    fun queryIfArmed(c: Context): String? {
        if (sent.get()) return null
        val now = System.currentTimeMillis()
        val localQ = memQuery
        val localAt = memAt
        if (localQ != null && localAt > 0L) {
            if (now - localAt <= WINDOW_MS) return localQ
            DebugLog.add("gemini", "expired (memory) after ${now - localAt}ms")
            clear(c)
            return null
        }
        val p = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val at = p.getLong(KEY_AT, 0L)
        val q = p.getString(KEY_QUERY, null)?.trim()?.takeIf { it.isNotEmpty() }
        if (at == 0L || q == null) return null
        if (now - at > WINDOW_MS) {
            DebugLog.add("gemini", "expired (prefs) after ${now - at}ms")
            clear(c)
            return null
        }
        memAt = at
        memQuery = q
        return q
    }

    fun clear(c: Context) {
        memAt = 0L
        memQuery = null
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        DebugLog.add("gemini", "flag cleared sent=${sent.get()}")
        LockAccessibilityService.instance?.onDisarmed()
    }
}
