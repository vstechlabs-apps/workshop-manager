package com.vstechlabs.crewroof.logic

import java.time.LocalDate

/** Names of the automatic copies. Other files in the folder are the user's own and are never touched. */
object AutoNames {
    private const val KEEP = 3
    private val OURS = Regex("crewroof-auto-\\d{4}-\\d{2}-\\d{2}\\.zip")

    fun name(day: LocalDate) = "crewroof-auto-$day.zip"
    fun newest(names: Collection<String>) = names.filter(OURS::matches).distinct().sortedDescending()
    fun old(names: Collection<String>) = newest(names).drop(KEEP)
}
