package com.vstechlabs.crewroof.logic

/** Every tap on the screen where one worker's day is put right. A day always keeps some hours, unless it is marked absent. */
object DayEdit {
    const val STEP = 30
    private const val MOST_OT = 12 * 60

    /** A whole day ([half] = half a day) where he already is; an absent worker starts at [home]. */
    fun whole(d: Day, home: Long, half: Boolean = false): Day {
        val want = if (half) d.full / 2 else d.full
        val parts = d.parts.ifEmpty { listOf(Part(home, 0)) }
        if (parts.size == 1) return d.copy(parts = listOf(parts[0].copy(minutes = want)))
        val kept = Book.fit(parts, want)
        val left = want - kept.sumOf { it.minutes }
        return d.copy(parts = kept.dropLast(1) + kept.last().let { it.copy(minutes = it.minutes + left) })
    }

    fun absent(d: Day) = d.copy(parts = emptyList())

    private fun change(d: Day, i: Int, f: (Part) -> Part) = d.copy(parts = d.parts.mapIndexed { n, p -> if (n == i) f(p) else p })

    fun place(d: Day, i: Int, site: Long) = change(d, i) { it.copy(site = site) }

    fun hours(d: Day, i: Int, by: Int): Day {
        val others = d.minutes - (d.parts.getOrNull(i)?.minutes ?: return d)
        val next = change(d, i) { it.copy(minutes = (it.minutes + by).coerceIn(0, (d.full - others).coerceAtLeast(0))) }
        return if (next.minutes + next.otMinutes == 0) d else next
    }

    fun overtime(d: Day, i: Int, by: Int): Day {
        val next = change(d, i) { it.copy(ot = (it.ot + by).coerceIn(0, MOST_OT)) }
        return if (next.minutes + next.otMinutes == 0) d else next
    }

    /** Went on to another site: the unused hours of the day, or half of the last place's. */
    fun split(d: Day, site: Long): Day {
        val last = d.parts.lastOrNull() ?: return d
        val free = d.full - d.minutes
        if (free > 0) return d.copy(parts = d.parts + Part(site, free))
        val move = last.minutes / 2 / STEP * STEP
        return d.copy(parts = d.parts.dropLast(1) + last.copy(minutes = last.minutes - move) + Part(site, move))
    }

    /** Takes a place out; its ordinary hours go to the one before it, or the one after the first. */
    fun remove(d: Day, i: Int): Day {
        if (d.parts.size < 2 || i !in d.parts.indices) return d
        val to = if (i == 0) 0 else i - 1
        return change(d.copy(parts = d.parts.filterIndexed { n, _ -> n != i }), to) { it.copy(minutes = it.minutes + d.parts[i].minutes) }
    }
}
