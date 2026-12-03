package com.minimal.launcher

import android.content.Context
import android.content.Intent
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Hidden debug ring (last [MAX] lines) for pen-mode and Gemini auto-send.
 * Persisted under the app's files dir. Long-press the search mode icon to share it.
 */
object DebugLog {
    private const val MAX = 200
    private const val FILE = "debug-ring.log"
    private val lines = ArrayDeque<String>(MAX)
    private val lock = Any()
    private var file: File? = null
    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private var writes = 0

    fun init(ctx: Context) {
        synchronized(lock) {
            file = File(ctx.applicationContext.filesDir, FILE)
            if (lines.isEmpty()) {
                try {
                    file?.takeIf { it.exists() }?.readLines()?.takeLast(MAX)?.forEach { lines.addLast(it) }
                } catch (_: Exception) {}
            }
        }
        add("log", "init")
    }

    fun add(tag: String, msg: String) {
        val line = "${fmt.format(Date())} $tag $msg"
        Log.d("MinimalSF/$tag", msg)
        synchronized(lock) {
            if (lines.size >= MAX) lines.removeFirst()
            lines.addLast(line)
            writes++
            val f = file ?: return
            try {
                if (writes % 20 == 0) f.writeText(lines.joinToString("\n") + "\n")
                else f.appendText(line + "\n")
            } catch (_: Exception) {}
        }
    }

    fun text(): String = synchronized(lock) { lines.joinToString("\n") }

    fun shareIntent(): Intent =
        Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "MinimalSF debug log")
            .putExtra(Intent.EXTRA_TEXT, text().ifBlank { "(empty)" })
}
