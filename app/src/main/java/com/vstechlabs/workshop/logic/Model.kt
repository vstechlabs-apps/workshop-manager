package com.vstechlabs.workshop.logic

import java.time.DayOfWeek

/** All money is in paise and all dates are days since 1970, so nothing is ever rounded by accident. */

enum class Role { WELDER, FABRICATOR, HELPER, PAINTER, OTHER }

/** What the shop makes. Used for sites and for the photos in the gallery. Names are saved: never rename one. */
enum class Work { GATE, GRILL, CAR_PORCH, SHED, ROOFING, RAILING, STAIRCASE, OTHER }

data class Worker(val id: Long, val name: String, val role: Role, val wage: Long, val ot: Long, val active: Boolean = true)

data class Site(
    val id: Long, val client: String, val work: Work, val place: String = "", val note: String = "", val labourOnly: Boolean = false, val done: Boolean = false,
)

/** Some hours of one day at one place. */
data class Part(val site: Long, val minutes: Int, val ot: Int = 0)

/**
 * One worker on one date. The wage, the overtime rate and the length of a full day are kept with it, so a later raise never
 * changes a day that is already counted. No parts = absent.
 */
data class Day(val worker: Long, val date: Long, val wage: Long, val ot: Long, val full: Int, val parts: List<Part>) {
    val minutes get() = parts.sumOf { it.minutes }
    val otMinutes get() = parts.sumOf { it.ot }
    val absent get() = parts.isEmpty()
}

enum class MoneyKind { ADVANCE, BONUS, CUT, PAID }

/** Cash to or from a worker. [date] is when; [forDay] is a day of the week it counts in, as Saturday's pay may be handed over on Monday. */
data class Money(val id: Long, val worker: Long, val kind: MoneyKind, val date: Long, val forDay: Long, val amount: Long, val note: String = "")

/** One picture of finished work. [file] is its name in the app's own gallery folder. */
data class Photo(val file: String, val work: Work, val title: String, val date: Long)

enum class ChangeKind { DAY, MONEY, WAGE }

/** A correction, kept so nobody has to argue about what it was before. */
data class Change(val at: Long, val worker: Long, val date: Long, val kind: ChangeKind, val from: String, val to: String)

data class Shop(
    val name: String = "", val phone: String = "", val payDay: DayOfWeek = DayOfWeek.SATURDAY, val full: Int = 480,
    val workers: List<Worker> = emptyList(), val sites: List<Site> = emptyList(), val days: List<Day> = emptyList(),
    val money: List<Money> = emptyList(), val photos: List<Photo> = emptyList(), val changes: List<Change> = emptyList(), val nextId: Long = 1,
) {
    val activeWorkers get() = workers.filter { it.active }
    fun worker(id: Long) = workers.find { it.id == id }
    fun site(id: Long) = sites.find { it.id == id }
    fun day(worker: Long, date: Long) = days.find { it.worker == worker && it.date == date }

    companion object {
        /** Stands for the workshop itself where a site is expected. */
        const val WORKSHOP = 0L
    }
}
