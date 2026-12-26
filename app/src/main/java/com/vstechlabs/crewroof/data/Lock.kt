package com.vstechlabs.crewroof.data

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Keeps the app closed until the phone's own lock (fingerprint, face or PIN) is opened. The app never sees any of these. */
class Lock(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private val flow = MutableStateFlow(false)
    /** False at every start of the app, and again after a minute away. */
    val open: StateFlow<Boolean> = flow
    private var left = 0L

    fun unlock() { flow.value = true }
    fun leave() { left = clock() }

    /** A minute is enough to pick a photo or send a bill without being asked again. */
    fun back() { if (left > 0 && clock() - left > AWAY) flow.value = false; left = 0 }

    companion object {
        private const val AWAY = 60_000L

        fun possible(ctx: Context) = ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure
    }
}
