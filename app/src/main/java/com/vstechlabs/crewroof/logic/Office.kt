package com.vstechlabs.crewroof.logic

/** How one site stands. All before GST, except what the client owes. */
data class SiteSum(
    val labour: Long, val materials: Long, val transport: Long, val other: Long, val hire: Long,
    /** Tool rent and materials that go on the client's bill, whether it is written yet or not. */
    val rent: Long, val billedSpends: Long,
    /** What the job brings in; null while no price is agreed and no bill is written. */
    val income: Long?, val clientTotal: Long?, val received: Long,
) {
    val spent get() = labour + materials + transport + other + hire
    val profit get() = income?.let { it - spent }
    val balance get() = clientTotal?.let { it - received }
}

/** The figures of a quotation or bill. */
data class PaperSum(val lines: Long, val discount: Long, val taxable: Long, val halfTax: Long, val total: Long) {
    /** What was added or taken off to come to full rupees. */
    val rounding get() = total - taxable - 2 * halfTax
}

/** The whole business between two dates. */
data class PeriodSum(val labour: Long, val materials: Long, val transport: Long, val other: Long, val hire: Long, val received: Long, val billed: Long, val cash: Long) {
    val spent get() = labour + materials + transport + other + hire
    val left get() = received - spent
}

/** Quotations, bills and the money of a site. */
object Office {
    fun amount(i: Item): Long = Pay.share(i.rate, i.quantity, 100).coerceAtMost(Rupee.MAX)

    fun size(typed: String): Long? = Tape.size(typed)

    fun sum(p: Paper): PaperSum {
        val lines = p.items.sumOf(::amount)
        val off = p.discount.coerceIn(0, lines)
        // CGST and SGST must be equal, so each half is rounded and not the whole.
        val half = Pay.share(lines - off, p.gst.toLong(), 200)
        return PaperSum(lines, off, lines - off, half, rupees(lines - off + 2 * half))
    }

    /** Bills are paid in full rupees: half a rupee and more goes up. */
    private fun rupees(paise: Long) = (paise + 50) / 100 * 100

    fun quantity(hundredths: Long): String = java.math.BigDecimal.valueOf(hundredths, 2).stripTrailingZeros().toPlainString().let { t -> Rupee.group(t.substringBefore('.')) + if ('.' in t) "." + t.substringAfter('.') else "" }

    // ---- work that is measured at the end

    /** Everything measured for a rate, with what is taken off; never below nothing. */
    fun measured(x: Rate): Long = x.parts.sumOf { if (it.off) -it.quantity else it.quantity }.coerceAtLeast(0)
    fun amount(x: Rate): Long = Pay.share(x.rate, measured(x), 100).coerceAtMost(Rupee.MAX)
    fun rates(s: Shop, site: Long) = s.rates.filter { it.site == site }

    /** Has no price yet, or isn't measured yet. */
    fun unready(x: Rate) = x.rate == 0L || measured(x) == 0L

    /** Something here is measured, so the client gets measurements and not only prices. */
    fun byTape(all: List<Rate>) = all.any { it.unit != Units.LUMP }

    /**
     * Keeps the priced items of a site in step with its kinds of work: one without a price for each [added] kind, and none for a [dropped] kind
     * that never got its price. A single kind of work is usually measured, several usually have a price each.
     */
    fun plan(s: Shop, site: Long, added: List<String>, dropped: List<String> = emptyList()): Shop {
        val kept = s.copy(rates = s.rates.filterNot { it.site == site && it.rate == 0L && it.name in dropped })
        val unit = if ((s.site(site) ?: return s).more.isEmpty()) Units.SQFT else Units.LUMP
        return added.filter { n -> rates(kept, site).none { it.name.equals(n, ignoreCase = true) } }.fold(kept) { a, n -> saveRate(a, Rate(0, site, n, unit, 0)) }
    }

    /** The price of the work before GST: what was agreed, or what the measuring came to. Null while that isn't known. */
    fun price(s: Shop, x: Site): Long? {
        if (!x.measured) return x.price.takeIf { it > 0 }
        val all = rates(s, x.id)
        // One item without a price or not measured yet would make the whole price, and the profit, look too small.
        if (all.isEmpty() || all.any(::unready)) return null
        return (all.sumOf(::amount) - (quoteOf(s, x.id)?.discount ?: 0)).coerceAtLeast(0)
    }

    /** GST percent of the quotation this site came from. */
    fun gst(s: Shop, site: Long) = quoteOf(s, site)?.gst ?: 0

    /** Adds a rate (id 0) or changes one. A lump sum has nothing to measure, so it counts as done. */
    fun saveRate(s: Shop, x: Rate): Shop {
        val y = if (x.unit == Units.LUMP) x.copy(parts = listOf(Measure("", "", 100))) else x
        return if (y.id == 0L) s.copy(rates = s.rates + y.copy(id = s.nextId), nextId = s.nextId + 1) else s.copy(rates = s.rates.map { if (it.id == y.id) y else it })
    }

    /** Another unit makes the old measurements meaningless. */
    fun changeRate(old: Rate, name: String, unit: String, rate: Long) = old.copy(name = name, unit = unit, rate = rate, parts = if (unit == old.unit) old.parts else emptyList())
    fun removeRate(s: Shop, id: Long) = s.copy(rates = s.rates.filter { it.id != id })

    /** Puts a part in: at [at], or at the end when there is no such part. */
    fun setPart(s: Shop, rate: Long, at: Int, m: Measure): Shop = s.rate(rate)?.let { x -> saveRate(s, x.copy(parts = if (at in x.parts.indices) x.parts.mapIndexed { n, p -> if (n == at) m else p } else x.parts + m)) } ?: s
    fun removePart(s: Shop, rate: Long, at: Int): Shop = s.rate(rate)?.let { x -> saveRate(s, x.copy(parts = x.parts.filterIndexed { n, _ -> n != at })) } ?: s

    // ---- quotations and bills

    fun open(i: Item) = i.quantity == 0L && i.rate > 0

    private fun next(s: Shop, k: PaperKind) = (s.papers.filter { it.kind == k }.maxOfOrNull { it.number } ?: 0) + 1

    /** Adds a paper (id 0) with the next number, or changes one. */
    fun save(s: Shop, p: Paper): Shop =
        if (p.id == 0L) s.copy(papers = s.papers + p.copy(id = s.nextId, number = next(s, p.kind)), nextId = s.nextId + 1) else s.copy(papers = s.papers.map { if (it.id == p.id) p else it })

    fun delete(s: Shop, id: Long) = s.copy(papers = s.papers.filter { it.id != id })

    /** Puts a line in: at [at], or at the end when there is no such line. */
    fun setItem(s: Shop, paper: Long, at: Int, i: Item): Shop = s.paper(paper)?.let { p -> save(s, p.copy(items = if (at in p.items.indices) p.items.mapIndexed { n, x -> if (n == at) i else x } else p.items + i)) } ?: s
    fun removeItem(s: Shop, paper: Long, at: Int): Shop = s.paper(paper)?.let { p -> save(s, p.copy(items = p.items.filterIndexed { n, _ -> n != at })) } ?: s

    /** The client agreed: the quotation becomes a site at its price. */
    fun accept(s: Shop, paper: Long): Shop {
        val p = s.paper(paper) ?: return s
        if (p.kind != PaperKind.QUOTE || p.site != 0L) return s
        val id = s.nextId
        val byTape = p.items.any(::open)
        val made = save(Book.saveSite(s, Site(0, p.client, p.work, p.place, price = if (byTape) 0 else sum(p).taxable, measured = byTape, more = p.more)), p.copy(site = id))
        if (!byTape) return made
        // Lines whose size is known already are measured; the others wait.
        return p.items.fold(made) { a, i -> saveRate(a, Rate(0, id, i.name, i.unit, i.rate, if (open(i)) emptyList() else listOf(Measure("", i.size, i.quantity)))) }
    }

    /** Lines typed before, newest first and each name once, so a price needn't be remembered. */
    fun known(s: Shop, typed: String): List<Item> {
        val t = typed.trim().lowercase()
        return s.papers.sortedByDescending { it.id }.flatMap { it.items }.filter { it.rate > 0 && it.name.isNotEmpty() && t in it.name.lowercase() && it.name.lowercase() != t }.distinctBy { it.name.lowercase() }.take(5)
    }

    private fun quoteOf(s: Shop, site: Long) = s.papers.filter { it.kind == PaperKind.QUOTE && it.site == site }.maxByOrNull { it.id }

    /** What the bill calls things, in the language of the app. */
    class Words(val labour: String, val rent: (Tool) -> String, val work: String)

    /**
     * A bill for a site, ready to be looked over: the quotation's lines or the agreed price, else the days worked with the price left open;
     * then tool rent if this site has it, and the materials the client pays.
     */
    fun bill(s: Shop, site: Long, today: Long, w: Words): Paper? {
        val x = s.site(site) ?: return null
        val quote = quoteOf(s, site)?.takeIf { !x.measured && sum(it).taxable == x.price }
        val work = when {
            x.measured -> rates(s, site).map { Item(it.name, it.unit, "", measured(it), it.rate) }
            quote != null -> quote.items
            x.price > 0 -> listOf(Item(w.work, Units.LUMP, "", 100, x.price))
            else -> {
                val days = Math.round(Pay.labour(s, site).sumOf { it.dayCount } * 100)
                if (days > 0) listOf(Item(w.labour, Units.DAY, quantity(days).replace(",", ""), days, 0)) else emptyList()
            }
        }
        val rent = rents(s, x, today).map { (y, days) -> Item(w.rent(s.tool(y.tool)!!), Units.DAY, "$days", days * 100L, y.rent) }
        val spends = s.spends.filter { it.site == site && it.billed }.sortedBy { it.date }.map { Item(listOf(it.name, it.quantity).filter { t -> t.isNotEmpty() }.joinToString(", "), Units.LUMP, "", 100, it.amount) }
        return Paper(0, PaperKind.BILL, 0, x.client, x.place, x.work, today, work + rent + spends, quoteOf(s, site)?.gst ?: 0, (if (x.measured) quoteOf(s, site) else quote)?.discount ?: 0, "", site, x.more)
    }

    private fun rents(s: Shop, x: Site, today: Long): List<Pair<Stay, Int>> =
        if (!x.rent) emptyList() else s.stays.filter { it.site == x.id && it.rent > 0 && s.tool(it.tool) != null }.map { it to Yard.days(s, it, today) }.filter { it.second > 0 }

    // ---- a site's money

    fun site(s: Shop, id: Long, today: Long): SiteSum {
        val x = s.site(id) ?: return SiteSum(0, 0, 0, 0, 0, 0, 0, null, null, 0)
        val spends = s.spends.filter { it.site == id }
        fun of(k: SpendKind) = spends.filter { it.kind == k }.sumOf { it.amount }
        val rent = rents(s, x, today).sumOf { (y, days) -> y.rent * days }
        val billed = spends.filter { it.billed }.sumOf { it.amount }
        val bills = s.papers.filter { it.kind == PaperKind.BILL && it.site == id }.map(::sum)
        val income = if (bills.isNotEmpty()) bills.sumOf { it.taxable } else price(s, x)?.let { it + rent + billed }
        val total = if (bills.isNotEmpty()) bills.sumOf { it.total } else income?.let { it + 2 * Pay.share(it, (quoteOf(s, id)?.gst ?: 0).toLong(), 200) }?.let(::rupees)
        return SiteSum(
            Pay.labour(s, id).sumOf { it.cost }, of(SpendKind.MATERIAL), of(SpendKind.TRANSPORT), of(SpendKind.OTHER),
            s.stays.filter { it.site == id }.sumOf { it.cost * Yard.days(s, it, today) }, rent, billed, income, total, s.receipts.filter { it.site == id }.sumOf { it.amount },
        )
    }

    /** Who still owes something, the largest first. */
    fun dues(s: Shop, today: Long): List<Pair<Site, Long>> = s.sites.mapNotNull { x -> site(s, x.id, today).balance?.takeIf { it > 0 }?.let { x to it } }.sortedByDescending { it.second }

    /** The job is over or its bill is written, so the balance can be asked for. */
    fun collectable(s: Shop, x: Site) = x.done || s.papers.any { it.kind == PaperKind.BILL && it.site == x.id }

    /** What came in and went out in [days]. Wages count on the day they were earned, everything else on its own date. */
    fun period(s: Shop, days: LongRange, today: Long): PeriodSum {
        fun of(k: SpendKind) = s.spends.filter { it.kind == k && it.date in days }.sumOf { it.amount }
        return PeriodSum(
            s.days.filter { it.date in days }.sumOf(Pay::of), of(SpendKind.MATERIAL), of(SpendKind.TRANSPORT), of(SpendKind.OTHER), s.stays.sumOf { it.cost * Yard.days(s, it, today, days) },
            s.receipts.filter { it.date in days }.sumOf { it.amount }, s.papers.filter { it.kind == PaperKind.BILL && it.date in days }.sumOf { sum(it).total },
            s.money.filter { (it.kind == MoneyKind.PAID || it.kind == MoneyKind.ADVANCE) && it.date in days }.sumOf { it.amount },
        )
    }

    /** Jobs finished in [days] whose profit is known. */
    fun finished(s: Shop, days: LongRange, today: Long): List<Pair<Site, Long>> = s.sites.filter { it.done && it.ended in days }.mapNotNull { x -> site(s, x.id, today).profit?.let { x to it } }

    /** A phone number as WhatsApp links need it, India unless it says otherwise. Null when it can't be one. */
    fun whatsapp(phone: String): String? {
        val d = phone.filter { it in '0'..'9' }
        return when {
            phone.trim().startsWith("+") -> d.takeIf { it.length in 8..15 }
            d.length == 10 -> "91$d"
            d.length == 11 && d[0] == '0' -> "91" + d.drop(1)
            d.length == 12 && d.startsWith("91") -> d
            else -> null
        }
    }

    fun addSpend(s: Shop, x: Spend): Shop = if (x.id == 0L) s.copy(spends = s.spends + x.copy(id = s.nextId), nextId = s.nextId + 1) else s.copy(spends = s.spends.map { if (it.id == x.id) x else it })
    fun removeSpend(s: Shop, id: Long) = s.copy(spends = s.spends.filter { it.id != id })
    fun addReceipt(s: Shop, x: Receipt): Shop = s.copy(receipts = s.receipts + x.copy(id = s.nextId), nextId = s.nextId + 1)
    fun removeReceipt(s: Shop, id: Long) = s.copy(receipts = s.receipts.filter { it.id != id })
}
