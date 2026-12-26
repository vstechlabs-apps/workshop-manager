package com.vstechlabs.crewroof

import android.app.Application
import android.content.Context
import com.vstechlabs.crewroof.data.AutoBackup
import com.vstechlabs.crewroof.data.Lock
import com.vstechlabs.crewroof.data.Prefs
import com.vstechlabs.crewroof.data.Store
import java.io.File
import kotlin.concurrent.thread
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

class App : Application() {
    val prefs by lazy { Prefs(this) }
    val lock by lazy { Lock() }
    private var opened: Store? = null

    /** The shop's records. The tests put in a new one, as if the app had been closed and opened again. */
    var store: Store
        @Synchronized get() = opened ?: Store(this).also { opened = it }
        @Synchronized set(v) { opened = v }

    private val scope = MainScope()

    /** Work that must be finished even when the screen it was started from is gone. */
    fun lifecycleFree(work: suspend () -> Unit) { scope.launch { work() } }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        thread { prefs; store } // read while the screen is still being set up
        AutoBackup.watch(this, scope)
        // Shared copies don't stay behind.
        thread {
            val old = System.currentTimeMillis() - 3_600_000
            File(cacheDir, "share").listFiles()?.forEach { if (it.lastModified() < old) it.delete() }
        }
    }
}

val Context.app: App get() = applicationContext as App
