package com.vstechlabs.crewroof.logic

import java.math.BigInteger
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Seven days that end on the pay day. */
data class Week(val end: LocalDate) {
    val start: LocalDate get() = end.minusDays(6)
    val dates: LongRange get() = start.toEpochDay()..end.toEpochDay()
    fun next() = Week(end.plusWeeks(1))
    fun before() = Week(end.minusWeeks(1))

    companion object {
        fun of(date: LocalDate, payDay: DayOfWeek) = Week(date.with(TemporalAdjusters.nextOrSame(payDay)))
    }
}

/** So many days, or so many hours of overtime, at one rate. */
data class RateLine(val minutes: Int, val full: Int, val rate: Long, val amount: Long)

/** What one worker earned, took and gets for one week. */
data class Slip(
    val worker: Worker, val week: Week, val opening: Long, val days: List<Day>, val work: List<RateLine>, val overtime: List<RateLine>,
    val money: List<Money>, val closing: Long, val due: Long,
) {
    fun sum(kind: MoneyKind) = money.filter { it.kind == kind }.sumOf { it.amount }
    val earned get() = work.sumOf { it.amount } + overtime.sumOf { it.amount }
    /** Nothing happened and nothing is owed. */
    val empty get() = days.isEmpty() && money.isEmpty() && opening == 0L
    val paid get() = sum(MoneyKind.PAID)
    val settled get() = due == 0L && (paid > 0 || closing <= 0)
}

data class Totals(val minutes: Int, val dayCount: Double, val otMinutes: Int, val earned: Long, val advances: Long, val absent: Int)

object Pay {
    /** a × b ÷ c, half up, without overflow. */
    internal fun share(a: Long, b: Long, c: Int): Long {
        val d = BigInteger.valueOf(c.toLong().coerceAtLeast(1))
        return (BigInteger.valueOf(a) * BigInteger.valueOf(b) * BigInteger.TWO + d).divide(d * BigInteger.TWO).toLong()
    }

    fun work(d: Day): Long = share(d.wage, d.minutes.toLong(), d.full)
    fun overtime(d: Day): Long = share(d.ot, d.otMinutes.toLong(), 60)
    fun of(d: Day): Long = work(d) + overtime(d)

    /** What each part of a day costs; together always exactly the day's pay. */
    fun parts(d: Day): List<Long> {
        var m = 0; var o = 0; var before = 0L
        return d.parts.map { p ->
            m += p.minutes; o += p.ot
            val now = share(d.wage, m.toLong(), d.full) + share(d.ot, o.toLong(), 60)
            (now - before).also { before = now }
        }
    }

    private fun signed(m: Money) = if (m.kind == MoneyKind.BONUS) m.amount else -m.amount

    /** All that was earned minus all that was given, up to and including [until]. Below zero = the worker took more than he earned. */
    fun balance(s: Shop, worker: Long, until: Long = Long.MAX_VALUE): Long =
        s.days.sumOf { if (it.worker == worker && it.date <= until) of(it) else 0L } + s.money.sumOf { if (it.worker == worker && it.forDay <= until) signed(it) else 0L }

    fun slip(s: Shop, w: Worker, week: Week): Slip {
        val days = s.days.filter { it.worker == w.id && it.date in week.dates }.sortedBy { it.date }
        val money = s.money.filter { it.worker == w.id && it.forDay in week.dates }.sortedWith(compareBy({ it.kind }, { it.date }, { it.id }))
        val closing = balance(s, w.id, week.dates.last)
        // Money paid in a later week settled the oldest debt first, so an old week never asks to be paid twice.
        val later = s.money.sumOf { if (it.worker == w.id && it.kind == MoneyKind.PAID && it.forDay > week.dates.last) it.amount else 0L }
        return Slip(
            w, week, balance(s, w.id, week.dates.first - 1), days,
            days.filter { it.minutes > 0 }.groupBy { it.wage to it.full }.map { (k, d) -> RateLine(d.sumOf { it.minutes }, k.second, k.first, d.sumOf(::work)) },
            days.filter { it.otMinutes > 0 }.groupBy { it.ot }.map { (k, d) -> RateLine(d.sumOf { it.otMinutes }, 60, k, d.sumOf(::overtime)) },
            money, closing, (closing - later).coerceAtLeast(0),
        )
    }

    /** Everyone who works here, and those who left but still have something in this week. */
    fun slips(s: Shop, week: Week): List<Slip> = s.workers.map { slip(s, it, week) }.filter { it.worker.active || !it.empty }

    fun month(s: Shop, worker: Long, month: YearMonth): Totals {
        val range = month.atDay(1).toEpochDay()..month.atEndOfMonth().toEpochDay()
        val d = s.days.filter { it.worker == worker && it.date in range }
        return Totals(
            d.sumOf { it.minutes }, d.sumOf { it.minutes.toDouble() / it.full.coerceAtLeast(1) }, d.sumOf { it.otMinutes }, d.sumOf(::of),
            s.money.filter { it.worker == worker && it.kind == MoneyKind.ADVANCE && it.date in range }.sumOf { it.amount }, d.count { it.absent },
        )
    }

    /** One worker at one site: how long, and what it cost. */
    data class Labour(val worker: Long, val minutes: Int, val otMinutes: Int, val dayCount: Double, val cost: Long)

    fun labour(s: Shop, site: Long): List<Labour> = s.days.filter { d -> d.parts.any { it.site == site } }.groupBy { it.worker }.map { (w, days) ->
        var min = 0; var ot = 0; var count = 0.0; var cost = 0L
        for (d in days) parts(d).forEachIndexed { i, c ->
            val p = d.parts[i]
            if (p.site == site) { min += p.minutes; ot += p.ot; count += p.minutes.toDouble() / d.full.coerceAtLeast(1); cost += c }
        }
        Labour(w, min, ot, count, cost)
    }.sortedByDescending { it.cost }
}
