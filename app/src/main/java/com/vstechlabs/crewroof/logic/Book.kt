package com.vstechlabs.crewroof.logic

/** Every change to the shop's records. Each function gives back a new [Shop]; nothing is changed in place. */
object Book {
    private const val MERGE = 10 * 60_000L
    private const val KEEP = 2000

    fun note(d: Day?): String = when {
        d == null -> "–"
        d.absent -> "0 h"
        else -> "${Span.hours(d.minutes)} h" + (if (d.otMinutes > 0) " + ${Span.hours(d.otMinutes)} h OT" else "") + " · ${Rupee.text(Pay.of(d))}"
    }

    /** Several taps on the same thing within a few minutes become one line, and going back to the start leaves none. */
    private fun log(s: Shop, c: Change): Shop {
        val last = s.changes.firstOrNull()
        val same = last != null && last.kind == c.kind && last.worker == c.worker && last.date == c.date && last.to == c.from && c.at - last.at in 0..MERGE && c.kind != ChangeKind.MONEY
        val list = if (same) listOf(c.copy(from = last!!.from)) + s.changes.drop(1) else listOf(c) + s.changes
        return s.copy(changes = list.filterIndexed { i, x -> i > 0 || x.from != x.to }.take(KEEP))
    }

    fun setDay(s: Shop, d: Day, now: Long): Shop {
        val old = s.day(d.worker, d.date)
        if (old == d) return s
        val next = s.copy(days = s.days.filterNot { it.worker == d.worker && it.date == d.date } + d)
        // The first mark is no correction.
        return if (old == null) next else log(next, Change(now, d.worker, d.date, ChangeKind.DAY, note(old), note(d)))
    }

    fun clearDay(s: Shop, worker: Long, date: Long, now: Long): Shop {
        val old = s.day(worker, date) ?: return s
        return log(s.copy(days = s.days - old), Change(now, worker, date, ChangeKind.DAY, note(old), note(null)))
    }

    /** A day at today's rates. Someone who left, or was deleted, gets none. */
    fun newDay(s: Shop, worker: Long, date: Long, parts: List<Part>): Day? = s.worker(worker)?.let { Day(it.id, date, it.wage, it.ot, s.full, parts) }

    /** Sends several workers to one place for the whole day. [site] null = absent. */
    fun assign(s: Shop, workers: Collection<Long>, date: Long, site: Long?, now: Long): Shop =
        workers.fold(s) { a, w -> newDay(a, w, date, if (site == null) emptyList() else listOf(Part(site, a.full)))?.let { setDay(a, it, now) } ?: a }

    private const val SLOT = 30

    /** A whole day at several places: equal shares in half hours, and what is left over goes to the first. */
    fun share(sites: List<Long>, full: Int): List<Part> {
        val each = full / sites.size.coerceAtLeast(1) / SLOT * SLOT
        return sites.mapIndexed { i, x -> Part(x, if (i == 0) full - each * (sites.size - 1) else each) }
    }

    /** Sends several workers to the same places on one day. */
    fun assignShared(s: Shop, workers: Collection<Long>, date: Long, sites: List<Long>, now: Long): Shop =
        workers.fold(s) { a, w -> newDay(a, w, date, share(sites, a.full))?.let { setDay(a, it, now) } ?: a }

    /** The last day before [date] on which anyone worked. */
    fun lastWorkDay(s: Shop, date: Long): Long? = s.days.filter { it.date < date && !it.absent }.maxOfOrNull { it.date }

    /** Puts everyone not marked yet where they were on the last work day: no overtime, no finished sites, a whole day unless it was split. */
    fun copyLast(s: Shop, date: Long, now: Long): Shop {
        val from = lastWorkDay(s, date) ?: return s
        return s.activeWorkers.filter { s.day(it.id, date) == null }.fold(s) { a, w ->
            val parts = a.day(w.id, from)?.parts.orEmpty().filter { it.minutes > 0 && open(a, it.site) }.map { it.copy(ot = 0) }
            if (parts.isEmpty()) a
            else setDay(a, newDay(a, w.id, date, if (parts.size == 1) listOf(parts[0].copy(minutes = a.full)) else fit(parts, a.full))!!, now)
        }
    }

    fun open(s: Shop, site: Long) = site == Shop.WORKSHOP || s.site(site)?.done == false

    /** Never more ordinary hours than a full day has; the rest is overtime, which is entered apart. */
    fun fit(parts: List<Part>, full: Int): List<Part> {
        var left = full
        return parts.map { p -> p.copy(minutes = p.minutes.coerceIn(0, left)).also { left -= it.minutes } }
    }

    fun addMoney(s: Shop, worker: Long, kind: MoneyKind, date: Long, forDay: Long, amount: Long, note: String): Shop =
        if (amount <= 0) s else s.copy(money = s.money + Money(s.nextId, worker, kind, date, forDay, amount.coerceAtMost(Rupee.MAX), note.trim()), nextId = s.nextId + 1)

    fun removeMoney(s: Shop, id: Long, now: Long): Shop {
        val m = s.money.find { it.id == id } ?: return s
        return log(s.copy(money = s.money - m), Change(now, m.worker, m.date, ChangeKind.MONEY, m.kind.name + " " + Rupee.text(m.amount), "–"))
    }

    /** Pays each of these what is still due for the week. */
    fun payAll(s: Shop, workers: Collection<Long>, week: Week, date: Long): Shop = workers.fold(s) { a, id ->
        val w = a.worker(id) ?: return@fold a
        addMoney(a, id, MoneyKind.PAID, date, week.dates.last, Pay.slip(a, w, week).due, "")
    }

    /** Adds a worker (id 0) or changes one. [from] = also count the days since then at the new rates. */
    fun saveWorker(s: Shop, w: Worker, now: Long, today: Long, from: Long? = null): Shop {
        if (w.id == 0L) return s.copy(workers = s.workers + w.copy(id = s.nextId), nextId = s.nextId + 1)
        val old = s.worker(w.id) ?: return s
        var next = s.copy(workers = s.workers.map { if (it.id == w.id) w else it })
        if (old.wage == w.wage && old.ot == w.ot) return next
        fun rates(x: Worker) = "${Rupee.text(x.wage)} · OT ${Rupee.text(x.ot)}"
        next = log(next, Change(now, w.id, today, ChangeKind.WAGE, rates(old), rates(w)))
        return if (from == null) next else next.copy(days = next.days.map { if (it.worker == w.id && it.date >= from) it.copy(wage = w.wage, ot = w.ot) else it })
    }

    fun saveSite(s: Shop, x: Site): Shop =
        if (x.id == 0L) s.copy(sites = s.sites + x.copy(id = s.nextId), nextId = s.nextId + 1) else s.copy(sites = s.sites.map { if (it.id == x.id) x else it })

    fun finish(s: Shop, site: Long, done: Boolean, today: Long): Shop = s.site(site)?.let { saveSite(s, it.copy(done = done, ended = if (done) today else 0)) } ?: s

    /** Only someone, or something, without any records can be deleted. Others are marked as left or finished. */
    fun canDeleteWorker(s: Shop, id: Long) = s.days.none { it.worker == id } && s.money.none { it.worker == id }
    fun canDeleteSite(s: Shop, id: Long) =
        s.days.none { d -> d.parts.any { it.site == id } } && s.stays.none { it.site == id } && s.spends.none { it.site == id } && s.receipts.none { it.site == id } && s.papers.none { it.site == id }
    fun deleteWorker(s: Shop, id: Long) = if (canDeleteWorker(s, id)) s.copy(workers = s.workers.filter { it.id != id }) else s
    fun deleteSite(s: Shop, id: Long) = if (canDeleteSite(s, id)) s.copy(sites = s.sites.filter { it.id != id }, rates = s.rates.filter { it.site != id }) else s

    /** Says what the business does. Lists the user has changed stay as they are. */
    fun setTrade(s: Shop, t: Trade): Shop {
        val old = s.trade ?: Trade.OTHER
        return s.copy(trade = t, roles = if (s.roles == old.roles) t.roles else s.roles, works = if (s.works == old.works) t.works else s.works)
    }

    /** What the user typed, as an entry of a list. "@" is kept for the app's own entries. */
    fun entry(typed: String) = typed.trim().trimStart('@').trim().take(40)

    fun addTo(list: List<String>, typed: String): List<String> = entry(typed).let { e -> if (e.isEmpty() || list.any { it.equals(e, ignoreCase = true) }) list else list + e }

    /** A list never gets empty, as every worker and site needs one of its entries. */
    fun removeFrom(list: List<String>, e: String): List<String> = if (list.size > 1) list - e else list

    /** The list for a form: also what is already chosen there, even when it has left the list. */
    fun choices(list: List<String>, chosen: String?) = if (chosen == null || chosen in list) list else list + chosen

    /** Photos of one kind (null = all) whose text has every typed word, newest first. */
    fun find(photos: List<Photo>, work: String?, query: String): List<Photo> {
        val words = query.lowercase().split(' ').filter { it.isNotEmpty() }
        return photos.filter { p -> (work == null || p.work == work) && words.all { it in p.title.lowercase() } }.sortedByDescending { it.date }
    }
}
