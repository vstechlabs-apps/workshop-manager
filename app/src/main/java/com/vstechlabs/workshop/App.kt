package com.vstechlabs.workshop

import android.app.Application
import android.content.Context
import com.vstechlabs.workshop.data.Prefs
import com.vstechlabs.workshop.data.Store
import java.io.File
import kotlin.concurrent.thread
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

class App : Application() {
    val prefs by lazy { Prefs(this) }
    val store by lazy { Store(this) }

    private val scope = MainScope()

    /** Work that must be finished even when the screen it was started from is gone. */
    fun lifecycleFree(work: suspend () -> Unit) { scope.launch { work() } }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        thread { prefs; store } // read while the screen is still being set up
        // Shared copies don't stay behind.
        thread {
            val old = System.currentTimeMillis() - 3_600_000
            File(cacheDir, "share").listFiles()?.forEach { if (it.lastModified() < old) it.delete() }
        }
    }
}

val Context.app: App get() = applicationContext as App
