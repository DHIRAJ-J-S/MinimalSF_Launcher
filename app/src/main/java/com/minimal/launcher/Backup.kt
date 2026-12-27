package com.minimal.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Settings as a JSON file (settings > back up settings). Only the keys listed here are written and read,
 * each checked for its type and range: a wrong type in the preferences would crash the home screen on
 * every start, so a damaged or hand-edited file must never get that far. A new setting in [Prefs] needs
 * a line here.
 *
 * Left out: todos (not settings), a custom font (its file isn't in the backup), tips already seen, and
 * MinimalSF Extended's own options, which live in the plugin.
 */
object Backup {
    private const val FORMAT_KEY = "minimalsf_settings"
    private const val FORMAT = 1
    const val MAX_SIZE = 1_000_000

    private val BOOLS = listOf("show_music", "music_only_playing", "use_24h", "search_bottom", "show_clock", "show_date",
        "show_ram", "hide_status_bar", "colour_icons", "hide_empty_search", "auto_launch_single", "show_wallpaper",
        "wallpaper_gradient", "show_todo", "todo_folded", "show_all_apps_button", "show_settings_button", "long_press_settings", "auto_keyboard",
        "all_apps_grid", "show_app_icons", "show_alphabet_scrubber", "floating_keyboard_left", "font_bold",
        "show_screen_time", "search_from_start", "search_fuzzy", "auto_launch_fuzzy", "keyword_replaces_name") + Prefs.MENU_ENTRIES.map { "show_${it.first}" }

    private val LONGS = mapOf("auto_delay" to 0L..600L, "wallpaper_dim" to Prefs.MIN_DIM..90L)
    private val INTS = mapOf("all_apps_grid_columns" to Prefs.MIN_GRID_COLUMNS..Prefs.MAX_GRID_COLUMNS)

    private val SIZES = listOf("small", "default", "large")
    private val CHOICES = mapOf("theme" to listOf("dark", "light", "system"), "am_pm_case" to listOf("phone", "lower", "upper"),
        "nav_style" to listOf("both", "icon", "text"), "shortcut_auto_launch" to listOf("same", "app", "shortcut", "never"),
        "font_style" to listOf("mono", "clean", "system", "custom"), "font_size" to SIZES, "clock_size" to SIZES,
        "web_search" to WebSearch.Engine.values().map { it.id })

    // Free text: gestures, keywords and folders (JSON), saved shortcuts and activities. Whatever reads them copes with bad entries.
    private val TEXTS = Prefs.Gesture.values().map { it.key } + listOf("app_keywords", "pinned_shortcuts", "saved_activities", "web_search_url", "folders")
    private const val HIDDEN = "hidden_apps"

    fun export(c: Context): String {
        val all = Prefs.store(c).all.toMutableMap()
        // These may still come from the plugin's old copy: write what's in effect
        all["colour_icons"] = Prefs.colourIcons(c)
        all["hide_empty_search"] = Prefs.hideEmptySearch(c)
        all["auto_launch_single"] = Prefs.autoLaunchSingle(c)
        Prefs.MENU_ENTRIES.forEach { (id, _) -> all["show_$id"] = Prefs.menuShows(c, id) }

        val settings = JSONObject()
        (BOOLS + LONGS.keys + INTS.keys + CHOICES.keys + TEXTS).forEach { k -> all[k]?.let { settings.put(k, it) } }
        settings.put(HIDDEN, JSONArray(Prefs.getHiddenApps(c).sorted()))
        return JSONObject().put(FORMAT_KEY, FORMAT).put("settings", settings).toString(2)
    }

    /** The settings in an exported file, or null if [text] isn't one. */
    fun parse(text: String): JSONObject? = try {
        JSONObject(text).takeIf { it.optInt(FORMAT_KEY) == FORMAT }?.getJSONObject("settings")
    } catch (_: Exception) { null }

    /** Replaces every setting with the one in [s]; anything missing or invalid goes back to its default. */
    fun import(c: Context, s: JSONObject) {
        val e = Prefs.store(c).edit()
        BOOLS.forEach { k -> (s.opt(k) as? Boolean)?.let { e.putBoolean(k, it) } ?: e.remove(k) }
        LONGS.forEach { (k, range) -> (s.opt(k) as? Number)?.toLong()?.takeIf { it in range }?.let { e.putLong(k, it) } ?: e.remove(k) }
        INTS.forEach { (k, range) -> (s.opt(k) as? Number)?.toInt()?.takeIf { it in range }?.let { e.putInt(k, it) } ?: e.remove(k) }
        CHOICES.forEach { (k, allowed) ->
            val v = (s.opt(k) as? String)?.takeIf { it in allowed }
            when {
                // The font file isn't in the backup: use the one on this phone, or keep the current font
                v == "custom" && Prefs.customFontPath(c).isEmpty() -> {}
                v != null -> e.putString(k, v)
                else -> e.remove(k)
            }
        }
        TEXTS.forEach { k -> (s.opt(k) as? String)?.let { e.putString(k, it) } ?: e.remove(k) }
        val hidden = s.optJSONArray(HIDDEN) ?: JSONArray()
        e.putStringSet(HIDDEN, (0 until hidden.length()).mapNotNull { hidden.opt(it) as? String }.toSet())
        e.apply()
        Prefs.dropCaches()
    }
}
