package com.minimal.launcher

import android.app.Application

/** Process-level setup (debug log) that must outlive a single Activity instance. */
class MinimalsfApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DebugLog.init(this)
    }
}
