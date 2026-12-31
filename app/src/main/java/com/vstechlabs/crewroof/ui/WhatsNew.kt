package com.vstechlabs.crewroof.ui

import com.vstechlabs.crewroof.R

/**
 * One-time "What's new" after an update (never on a fresh install). Every build with user-visible changes adds an entry here,
 * newest first, with its lines in both languages, and updates the `tips` array where a feature was added or changed.
 */
object WhatsNew {
    class Release(val code: Int, val name: String, val lines: Int)

    val HISTORY = listOf(
        Release(5, "0.5.0", R.array.new_5),
        Release(4, "0.4.0", R.array.new_4),
        Release(3, "0.3.0", R.array.new_3),
        Release(2, "0.2.0", R.array.new_2),
        Release(1, "0.1.0", R.array.new_1),
    )

    /** What to show someone who last saw [seen] (0 = fresh install, so nothing is new to them). */
    fun since(seen: Int, history: List<Release> = HISTORY): List<Release> = if (seen == 0) emptyList() else history.filter { it.code > seen }
}
