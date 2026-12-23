package com.minimal.launcher

import android.content.Context

/**
 * Text shown to people lives in res/values/strings.xml (and its translations), read through [str].
 * Set from every activity before anything is drawn, so objects without a Context can use it too.
 */
object Str {
    lateinit var app: Context
}

/** Without [args] the text is used as written: formatting it would crash on a "%". */
fun str(id: Int, vararg args: Any): String = if (args.isEmpty()) Str.app.getString(id) else Str.app.getString(id, *args)
