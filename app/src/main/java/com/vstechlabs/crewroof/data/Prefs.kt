package com.vstechlabs.crewroof.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

const val PHONE = "PHONE"

data class Settings(
    /** SYSTEM, LIGHT or DARK. */
    val dark: String = "SYSTEM",
    /** A Palette name, or [PHONE] for the colours of the phone's wallpaper. */
    val theme: String = "STEEL",
    /** Language tag, or empty to follow the phone. */
    val language: String = "",
    /** Language of the payslips, which the workers read; empty = as the app. */
    val slipLanguage: String = "ml",
    /** Language of quotations and bills, which the clients read. */
    val paperLanguage: String = "en",
    /** Shop name and phone number on shared photos. */
    val stamp: Boolean = true,
    /** When the last backup was made; 0 = never. */
    val backup: Long = 0,
    /** Folder for automatic copies, empty = off; when the last one was made, and whether it failed. */
    val autoFolder: String = "", val autoLast: Long = 0, val autoFailed: Boolean = false,
    /** Ask for the phone's fingerprint or PIN. */
    val lock: Boolean = false,
)

/** How the app looks and behaves on this phone. The shop's records are in [Store]. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val flow = MutableStateFlow(Settings().let { d ->
        Settings(
            sp.getString("dark", d.dark)!!, sp.getString("theme", d.theme)!!, sp.getString("language", d.language)!!,
            sp.getString("slipLanguage", d.slipLanguage)!!, sp.getString("paperLanguage", d.paperLanguage)!!, sp.getBoolean("stamp", d.stamp), sp.getLong("backup", d.backup),
            sp.getString("autoFolder", d.autoFolder)!!, sp.getLong("autoLast", d.autoLast), sp.getBoolean("autoFailed", d.autoFailed), sp.getBoolean("lock", d.lock),
        )
    })
    val settings: StateFlow<Settings> = flow

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        val s = change(flow.value)
        flow.value = s
        sp.edit {
            putString("dark", s.dark); putString("theme", s.theme); putString("language", s.language)
            putString("slipLanguage", s.slipLanguage); putString("paperLanguage", s.paperLanguage); putBoolean("stamp", s.stamp); putLong("backup", s.backup)
            putString("autoFolder", s.autoFolder); putLong("autoLast", s.autoLast); putBoolean("autoFailed", s.autoFailed); putBoolean("lock", s.lock)
        }
    }

    /** Version whose "What's new" was last seen; 0 on a fresh install. */
    var whatsNewSeen: Int
        get() = sp.getInt("whatsNewSeen", 0)
        set(v) = sp.edit { putInt("whatsNewSeen", v) }
}
