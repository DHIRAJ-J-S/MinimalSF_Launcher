package com.minimal.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A folder in all apps. [apps] are app keys (see [AppInfo.key]); an app is in one folder at most. */
class Folder(val name: String, val apps: Set<String>)

/** The folders, sorted by name. Saved as JSON: {"work": ["com.slack", ...]}. */
object Folders {
    private var source: String? = null
    private var cache: List<Folder> = emptyList()

    fun all(c: Context): List<Folder> {
        val json = Prefs.folders(c)
        if (json != source) { cache = parse(json); source = json }
        return cache
    }

    /** Copes with anything: the text may come from a hand-edited backup. */
    private fun parse(json: String): List<Folder> {
        val o = try { JSONObject(json.ifEmpty { "{}" }) } catch (_: Exception) { return emptyList() }
        val seen = HashSet<String>()
        return o.keys().asSequence().toList().filter { it.isNotBlank() }.map { name ->
            val a = o.optJSONArray(name) ?: JSONArray()
            Folder(name, (0 until a.length()).mapNotNull { a.opt(it) as? String }.filter { seen.add(it) }.toSet())
        }.sortedBy { SearchText.fold(it.name) }
    }

    private fun save(c: Context, folders: List<Folder>) {
        val o = JSONObject()
        folders.forEach { o.put(it.name, JSONArray(it.apps.sorted())) }
        Prefs.setFolders(c, o.toString())
    }

    /** What's left of a typed name: the slash is ours, and the name has to fit on a line. */
    fun clean(name: String) = name.replace("/", "").replace('\n', ' ').trim().take(30).trim()

    fun named(c: Context, name: String) = all(c).firstOrNull { it.name.equals(name, ignoreCase = true) }
    fun of(c: Context, key: String) = all(c).firstOrNull { key in it.apps }

    /** Puts [keys] in the folder called [name] and nothing else, taking them out of any other. Makes the folder if needed. */
    fun set(c: Context, name: String, keys: Set<String>) {
        val real = named(c, name)?.name ?: name
        save(c, all(c).filter { it.name != real }.map { Folder(it.name, it.apps - keys) } + Folder(real, keys))
    }

    fun add(c: Context, name: String, key: String) = set(c, name, (named(c, name)?.apps ?: emptySet()) + key)
    fun remove(c: Context, key: String) = save(c, all(c).map { Folder(it.name, it.apps - key) })
    fun delete(c: Context, name: String) = save(c, all(c).filter { it.name != name })

    /** Renames, or joins the folder that already has the new name. */
    fun rename(c: Context, old: String, new: String) {
        val apps = named(c, old)?.apps ?: return
        val into = named(c, new)?.takeIf { it.name != old && !old.equals(new, ignoreCase = true) }
        delete(c, old)
        set(c, into?.name ?: new, (into?.apps ?: emptySet()) + apps)
    }

    /** Drops apps that were uninstalled. */
    fun prune(c: Context, isGone: (String) -> Boolean) {
        val now = all(c)
        val keep = now.map { f -> Folder(f.name, f.apps.filterNot(isGone).toSet()) }
        if (keep.sumOf { it.apps.size } != now.sumOf { it.apps.size }) save(c, keep)
    }
}

/**
 * One row (or grid cell) of the app list: an [app], a [folder] with its [apps], or neither, a gap that keeps
 * an open folder's cells apart from the rest of the grid.
 */
class AppRow(val app: AppInfo? = null, val folder: String? = null, val apps: List<AppInfo> = emptyList(),
             val open: Boolean = false, val inside: Inside? = null, val gap: Int = 0) {
    /** Where a row sits in the open folder. [column] is the folder's own, for the line that joins them. */
    data class Inside(val line: Int, val last: Boolean, val column: Int)

    val key: String get() = app?.key ?: folder?.let { "folder:$it" } ?: "gap:$gap"

    companion object {
        /** All apps: folders first, then every app that isn't in one. [columns] is 0 for the list. */
        fun allApps(apps: List<AppInfo>, folders: List<Folder>, openFolder: String?, columns: Int): List<AppRow> {
            val placed = folders.flatMapTo(HashSet()) { it.apps }
            val top = folders.map { f -> AppRow(folder = f.name, apps = apps.filter { it.key in f.apps }, open = f.name == openFolder) } +
                apps.filter { it.key !in placed }.map { AppRow(it) }
            val i = top.indexOfFirst { it.open }
            val inside = if (i < 0) emptyList() else top[i].apps
            if (inside.isEmpty()) return top
            if (columns == 0) return top.take(i + 1) +
                inside.mapIndexed { n, app -> AppRow(app, inside = Inside(n, n == inside.lastIndex, 0)) } + top.drop(i + 1)
            // Grid: under the folder's whole line, with gaps filling both that line and the folder's last one
            val at = minOf((i / columns + 1) * columns, top.size)
            val lines = (inside.size + columns - 1) / columns
            var gap = 0
            return top.take(at) + List((columns - at % columns) % columns) { AppRow(gap = ++gap) } +
                List(lines * columns) { n -> AppRow(inside.getOrNull(n), inside = Inside(n / columns, n / columns == lines - 1, i % columns), gap = if (n < inside.size) 0 else ++gap) } +
                top.drop(at)
        }
    }
}
