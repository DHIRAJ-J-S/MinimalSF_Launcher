package com.minimal.launcher

import org.junit.Assert.*
import org.junit.Test

class SearchTest {
    private fun fuzzy(label: String, q: String) = SearchText.fuzzy(SearchText.fold(label), q)

    @Test fun compactLeavesLettersAndDigits() {
        assertEquals("openinwhatsapp", SearchText.compact(SearchText.fold("Open in WhatsApp")))
        assertEquals("fdroid", SearchText.compact(SearchText.fold("F-Droid")))
        assertEquals("etrade", SearchText.compact(SearchText.fold("E*Trade")))
        assertEquals("हिन्दी", SearchText.compact("हिन्दी"))
        assertEquals("", SearchText.compact("*-"))
    }

    @Test fun fuzzyFindsLettersInOrder() {
        assertArrayEquals(intArrayOf(0, 8, 10), fuzzy("Open in WhatsApp", "owa")!!.at)
        assertArrayEquals(intArrayOf(0, 2, 3), fuzzy("F-Droid", "fdr")!!.at)
        assertNotNull(fuzzy("E*Trade", "etr"))
        assertNull(fuzzy("F-Droid", "fdx"))
        assertNull(fuzzy("F-Droid", "dfr"))
        assertNull(fuzzy("ab", "abb"))
        assertNull(fuzzy("", "a"))
    }

    @Test fun fuzzyPrefersWordStartsAndRuns() {
        // The m of "maps", not the one in "gamma"
        assertArrayEquals(intArrayOf(0, 6), fuzzy("gamma maps", "gm")!!.at)
        assertTrue(fuzzy("Google Maps", "gm")!!.score > fuzzy("Magnum", "gm")!!.score)
        assertTrue(fuzzy("xx cal", "cal")!!.score > fuzzy("c xa xl", "cal")!!.score)
    }

    @Test fun highlightShowsWhatMatched() {
        assertArrayEquals(intArrayOf(5, 6), SearchText.highlight("open in", "in", false))
        assertArrayEquals(intArrayOf(0, 2, 3), SearchText.highlight("f-droid", "fdr", false))
        assertNull(SearchText.highlight("open in whatsapp", "owa", false))
        assertArrayEquals(intArrayOf(0, 8, 10), SearchText.highlight("open in whatsapp", "owa", true))
        assertNull(SearchText.highlight("open", "*", true))
    }

    @Test fun slashCommands() {
        fun parsed(s: String) = SearchCommand.parse(s)?.let { it.action to it.query }
        assertNull(parsed("firefox"))
        assertEquals(null to "firefox", parsed("/firefox"))
        assertEquals(null to "i", parsed("/i"))
        assertEquals(SearchCommand.Action.INFO to "", parsed("/i "))
        assertEquals(SearchCommand.Action.UNINSTALL to "fire fox", parsed(" /D fire fox "))
        assertEquals(SearchCommand.Action.KEYWORD to "firefox", parsed("\uFF0Fk firefox"))
        assertEquals(null to "x firefox", parsed("/x firefox"))
    }
}
