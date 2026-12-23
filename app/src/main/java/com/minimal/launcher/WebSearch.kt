package com.minimal.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * "?" in the search bar: "?example.com" opens the site, "?anything else" searches the web. Both go to
 * whichever app opens links, so MinimalSF itself needs no internet permission.
 */
object WebSearch {
    enum class Engine(val id: String, val label: String, val url: String) {
        DUCKDUCKGO("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s"),
        GOOGLE("google", "Google", "https://www.google.com/search?q=%s"),
        BING("bing", "Bing", "https://www.bing.com/search?q=%s"),
        BRAVE("brave", "Brave", "https://search.brave.com/search?q=%s"),
        CUSTOM("custom", "", "");
    }

    /** The chosen engine; null until one is chosen, or when the custom one's address isn't usable. */
    fun engine(c: Context): Engine? = Engine.values().firstOrNull { it.id == Prefs.webSearch(c) }
        ?.takeIf { it != Engine.CUSTOM || customUrl(Prefs.webSearchUrl(c)) != null }

    fun name(c: Context): String? = engine(c)?.let { if (it == Engine.CUSTOM) Uri.parse(Prefs.webSearchUrl(c)).host else it.label }

    /** What follows the "?", or null when [raw] isn't a web search. Also the ones Asian and Arabic keyboards type. */
    fun query(raw: String): String? = raw.trimStart().takeIf { it.isNotEmpty() && it[0] in "?\uFF1F\u061F" }?.drop(1)?.trim()

    // Any ending counts, in any script (\p{M}: vowel signs, as in .இந்தியா)
    private val HOST = Regex("""(?:[\p{L}\p{M}\p{N}](?:[\p{L}\p{M}\p{N}-]*[\p{L}\p{M}\p{N}])?\.)+([\p{L}\p{M}]{2,}|xn--[a-z0-9-]+)(:\d{1,5})?([/?#]\S*)?""", RegexOption.IGNORE_CASE)
    private val LOCAL = Regex("""(localhost|\d{1,3}(\.\d{1,3}){3})(:\d{1,5})?([/?#]\S*)?""", RegexOption.IGNORE_CASE)
    private val WEB = Regex("""(https?)://(\S+)""", RegexOption.IGNORE_CASE)
    // Written like a site but always a file or a library: "node.js", "notes.txt"
    private val NOT_SITES = setOf("js", "ts", "jsx", "tsx", "txt", "pdf", "html", "htm", "css", "json", "xml", "yml", "yaml", "csv",
        "jpg", "jpeg", "png", "gif", "svg", "mp3", "mp4", "exe", "apk", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "kt", "java", "php", "cpp")

    // Endings common enough to undo a keyboard's space after the dot: "github. com", but not "mr. bean"
    private val COMMON = setOf("com", "org", "net", "io", "dev", "app", "in", "co", "me", "ai", "edu", "gov", "info", "xyz", "site", "tv", "uk", "de", "eu")

    /** The address to open when [q] is one, otherwise null. Only ever http or https. */
    fun site(q: String): String? {
        WEB.matchEntire(q)?.let { return it.groupValues[1].lowercase() + "://" + it.groupValues[2] }
        // Devices on the home network rarely have https
        if (LOCAL.matches(q)) return "http://$q"
        // No site name is longer; matching a huge pasted text could overflow the stack
        if (q.substringBefore('/').substringBefore('?').substringBefore('#').length > 260) return null
        if (". " in q) {
            val joined = q.replace(". ", ".")
            val ending = joined.substringBefore('/').substringAfterLast('.').lowercase()
            return if (joined.none { it.isWhitespace() } && "://" !in joined && ending in COMMON) site(joined) else null
        }
        val m = HOST.matchEntire(q) ?: return null
        val plainName = m.groupValues[2].isEmpty() && m.groupValues[3].isEmpty()
        return if (plainName && m.groupValues[1].lowercase() in NOT_SITES) null else "https://$q"
    }

    /** Opens [q]; the first search asks which engine to use. [onOpened] runs once something opened. */
    fun open(c: Context, q: String, onOpened: () -> Unit) {
        val site = site(q)
        if (site != null) { view(c, site, onOpened); return }
        val e = engine(c)
        if (e == null) { choose(c) { open(c, q, onOpened) }; return }
        view(c, (if (e == Engine.CUSTOM) Prefs.webSearchUrl(c) else e.url).replace("%s", Uri.encode(q)), onOpened)
    }

    private fun view(c: Context, url: String, onOpened: () -> Unit) {
        try {
            c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            onOpened()
        } catch (_: Exception) { Toast.makeText(c, str(R.string.no_browser_found), Toast.LENGTH_SHORT).show() }
    }

    fun choose(c: Context, onChosen: () -> Unit) {
        val all = Engine.values()
        MinimalDialog.singleChoice(c, title = str(R.string.search_the_web_with),
            items = all.map { if (it == Engine.CUSTOM) str(R.string.custom_search) else it.label }.toTypedArray(),
            checkedIndex = engine(c)?.ordinal ?: -1) {
            if (all[it] == Engine.CUSTOM) askUrl(c, Prefs.webSearchUrl(c), onChosen)
            else { Prefs.setWebSearch(c, all[it].id); onChosen() }
        }
    }

    private fun askUrl(c: Context, prefill: String, onChosen: () -> Unit) {
        MinimalDialog.textInput(c, str(R.string.custom_search_address), "https://example.com/search?q=%s", prefill) { text ->
            val url = customUrl(text)
            if (url == null) {
                Toast.makeText(c, str(R.string.put_s_where_the_search_goes), Toast.LENGTH_LONG).show()
                askUrl(c, text, onChosen)
            } else { Prefs.setWebSearchUrl(c, url); Prefs.setWebSearch(c, Engine.CUSTOM.id); onChosen() }
        }
    }

    /** [text] as a usable search address, or null. "…?q=" is fine too: the search goes at the end. */
    private fun customUrl(text: String): String? {
        val withSearch = if ("%s" !in text && text.endsWith("=")) "$text%s" else text
        if ("%s" !in withSearch) return null
        val url = if ("://" in withSearch) withSearch else "https://$withSearch"
        return url.takeIf { site(it) != null && !Uri.parse(it.replace("%s", "a")).host.isNullOrEmpty() }
    }
}
