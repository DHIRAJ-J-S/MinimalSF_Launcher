package com.minimal.launcher

/**
 * "/" in the search bar: "/firefox" shows the app without opening it, and with a letter first Enter does
 * something else to it: "/i firefox" app info, "/d firefox" uninstall, "/k firefox" set a keyword.
 * [action] is null without a letter.
 */
class SearchCommand private constructor(val action: Action?, val query: String) {
    enum class Action(val letter: Char, val label: Int) {
        INFO('i', R.string.app_info), UNINSTALL('d', R.string.uninstall), KEYWORD('k', R.string.set_keyword)
    }

    companion object {
        /** Null when [raw] isn't a command. Also takes the slash Asian keyboards type. */
        fun parse(raw: String): SearchCommand? {
            val s = raw.trimStart()
            if (s.isEmpty() || s[0] !in "/\uFF0F") return null
            // The space makes the difference: "/i " is app info, "/i" is still any app with an i
            val action = if (s.length > 2 && s[2].isWhitespace()) Action.values().firstOrNull { it.letter == s[1].lowercaseChar() } else null
            return SearchCommand(action, s.drop(if (action == null) 1 else 3).trim())
        }
    }
}
