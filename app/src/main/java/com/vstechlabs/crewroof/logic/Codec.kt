package com.vstechlabs.crewroof.logic

import java.time.DayOfWeek

/**
 * The records as text, one line each: for the app's own file and for backups. A last line with the number of lines shows that nothing
 * is missing. Fields may only be added at the end of a line, so that old backups stay readable.
 */
object Codec {
    private const val HEAD = "CREWROOF\t1"
    val PHOTO_NAME = Regex("[a-z0-9-]{1,60}\\.jpg")

    private fun esc(t: String) = t.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "")
    private fun raw(t: String): String {
        val b = StringBuilder(); var i = 0
        while (i < t.length) {
            val c = t[i++]
            if (c != '\\' || i == t.length) b.append(c) else when (val n = t[i++]) { 't' -> b.append('\t'); 'n' -> b.append('\n'); else -> b.append(n) }
        }
        return b.toString()
    }

    private fun line(vararg f: Any) = f.joinToString("\t") { esc(it.toString()) }
    private fun list(t: String) = t.split('\n').filter { it.isNotEmpty() }.also { require(it.isNotEmpty()) }
    private fun bit(b: Boolean) = if (b) 1 else 0

    fun encode(s: Shop): String {
        val out = ArrayList<String>()
        out += line("S", s.name, s.phone, s.payDay.name, s.full, s.nextId, s.trade?.name.orEmpty(), s.roles.joinToString("\n"), s.works.joinToString("\n"))
        s.workers.forEach { out += line("W", it.id, it.name, it.role, it.wage, it.ot, bit(it.active)) }
        s.sites.forEach { out += line("P", it.id, it.client, it.work, it.place, it.note, bit(it.labourOnly), bit(it.done)) }
        s.days.forEach { d -> out += line("D", d.worker, d.date, d.wage, d.ot, d.full, d.parts.joinToString(",") { "${it.site}:${it.minutes}:${it.ot}" }) }
        s.money.forEach { out += line("M", it.id, it.worker, it.kind, it.date, it.forDay, it.amount, it.note) }
        s.photos.forEach { out += line("G", it.file, it.work, it.title, it.date) }
        s.changes.forEach { out += line("C", it.at, it.worker, it.date, it.kind, it.from, it.to) }
        return HEAD + "\n" + out.joinToString("\n") + "\nE\t${out.size}\n"
    }

    /** Null when the text is damaged, cut short or not ours: half of the wages would be worse than none. */
    fun decode(text: String): Shop? = try { read(text) } catch (_: RuntimeException) { null }

    private fun read(text: String): Shop? {
        val lines = text.trimEnd('\n').split('\n')
        if (lines.size < 3 || lines[0] != HEAD || lines.last() != "E\t${lines.size - 2}") return null
        var s = Shop()
        val w = ArrayList<Worker>(); val p = ArrayList<Site>(); val d = ArrayList<Day>(); val m = ArrayList<Money>(); val g = ArrayList<Photo>(); val c = ArrayList<Change>()
        for (l in lines.subList(1, lines.size - 1)) {
            val f = l.split('\t').map(::raw)
            fun n(i: Int) = f[i].toLong()
            when (f[0]) {
                "S" -> s = s.copy(name = f[1], phone = f[2], payDay = DayOfWeek.valueOf(f[3]), full = f[4].toInt().also { require(it in 60..1440) }, nextId = n(5), trade = f[6].ifEmpty { null }?.let(Trade::valueOf), roles = list(f[7]), works = list(f[8]))
                "W" -> w += Worker(n(1), f[2], f[3], n(4), n(5), f[6] == "1")
                "P" -> p += Site(n(1), f[2], f[3], f[4], f[5], f[6] == "1", f[7] == "1")
                "D" -> d += Day(n(1), n(2), n(3), n(4), f[5].toInt(), f[6].split(',').filter { it.isNotEmpty() }.map { x -> x.split(':').let { Part(it[0].toLong(), it[1].toInt(), it[2].toInt()) } })
                "M" -> m += Money(n(1), n(2), MoneyKind.valueOf(f[3]), n(4), n(5), n(6), f[7])
                "G" -> g += Photo(f[1].also { require(PHOTO_NAME.matches(it)) }, f[2], f[3], n(4))
                "C" -> c += Change(n(1), n(2), n(3), ChangeKind.valueOf(f[4]), f[5], f[6])
                // A newer version of the app wrote something this one doesn't know. Leaving it out would lose it.
                else -> return null
            }
        }
        return s.copy(workers = w, sites = p, days = d, money = m, photos = g, changes = c)
    }
}
