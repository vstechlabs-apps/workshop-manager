package com.vstechlabs.crewroof.logic

/** Where the tools are, and what they cost and earn. */
object Yard {
    fun at(s: Shop, tool: Long): Stay? = s.stays.find { it.tool == tool && it.to == 0L }
    fun place(s: Shop, tool: Long): Long = at(s, tool)?.site ?: Shop.WORKSHOP
    fun here(s: Shop, site: Long): List<Tool> = s.tools.filter { it.active && place(s, it.id) == site }

    /** What the client pays per day: the tool's own rent, or for a hired-in one what we pay plus the owner's margin. */
    fun rent(s: Shop, t: Tool): Long = when {
        !t.hired -> t.rent
        s.marginPercent -> t.cost + Pay.share(t.cost, s.margin, 100)
        else -> t.cost + s.margin
    }

    /** Days at the site, first and last included. None after the site was finished, even if the tool was forgotten there. */
    fun days(s: Shop, y: Stay, today: Long, within: LongRange = 0..Long.MAX_VALUE): Int {
        val ended = s.site(y.site)?.takeIf { it.done && it.ended > 0 }?.ended ?: Long.MAX_VALUE
        return (minOf(if (y.to == 0L) today else y.to, ended, within.last) - maxOf(y.from, within.first) + 1).coerceIn(0, 36_500).toInt()
    }

    /**
     * Takes tools to a site, or back to the workshop. The day a tool comes back counts for the site it leaves; when it goes on to another
     * site that same day, it counts only for the new one, so no day is ever charged twice.
     */
    fun move(s: Shop, tools: Collection<Long>, site: Long, date: Long): Shop = tools.fold(s) { a, id ->
        val t = a.tool(id) ?: return@fold a
        if (place(a, id) == site) return@fold a
        val last = if (site == Shop.WORKSHOP) date else date - 1
        // Stays that begin after the day of the move were a mistake that is being put right.
        val kept = a.stays.mapNotNull { y -> if (y.tool != id) y else if (y.to == 0L || y.to > last) y.copy(to = last).takeIf { it.from <= last } else y }
        if (site == Shop.WORKSHOP) return@fold a.copy(stays = kept)
        // Back at the same site without a day in between: the old stay simply goes on.
        val before = kept.find { it.tool == id && it.site == site && it.to == last && it.rent == rent(a, t) && it.cost == cost(t) }
        if (before != null) a.copy(stays = kept.map { if (it === before) it.copy(to = 0) else it })
        else a.copy(stays = kept + Stay(a.nextId, id, site, date, 0, rent(a, t), cost(t)), nextId = a.nextId + 1)
    }

    private fun cost(t: Tool) = if (t.hired) t.cost else 0

    /** Adds a tool (id 0) or changes one. New rates count from [today] on where the tool is now; days before keep the old ones. */
    fun saveTool(s: Shop, t: Tool, today: Long): Shop {
        if (t.id == 0L) return s.copy(tools = s.tools + t.copy(id = s.nextId), nextId = s.nextId + 1)
        val old = s.tool(t.id) ?: return s
        val next = s.copy(tools = s.tools.map { if (it.id == t.id) t else it })
        val y = at(s, t.id) ?: return next
        if (!t.active) return move(next, listOf(t.id), Shop.WORKSHOP, today)
        // A rate that was set for this site alone stays.
        if (y.rent != rent(s, old) || y.cost != cost(old) || (rent(next, t) == y.rent && cost(t) == y.cost)) return next
        if (y.from >= today) return next.copy(stays = next.stays.map { if (it.id == y.id) it.copy(rent = rent(next, t), cost = cost(t)) else it })
        return next.copy(
            stays = next.stays.map { if (it.id == y.id) it.copy(to = today - 1) else it } + Stay(next.nextId, t.id, y.site, today, 0, rent(next, t), cost(t)), nextId = next.nextId + 1,
        )
    }

    fun saveStay(s: Shop, y: Stay) = if (y.to != 0L && y.to < y.from) s else s.copy(stays = s.stays.map { if (it.id == y.id) y else it })
    fun removeStay(s: Shop, id: Long) = s.copy(stays = s.stays.filter { it.id != id })
    fun canDelete(s: Shop, tool: Long) = s.stays.none { it.tool == tool }
    fun delete(s: Shop, tool: Long) = if (canDelete(s, tool)) s.copy(tools = s.tools.filter { it.id != tool }) else s

    /** The next free code for a name: W-01 for the first welding machine, W-02 for the second. */
    fun code(s: Shop, name: String): String {
        val c = name.trim().firstOrNull()?.takeIf { it.uppercaseChar() in 'A'..'Z' }?.uppercase() ?: "T"
        var n = 1
        while (s.tools.any { it.code.equals("$c-%02d".format(java.util.Locale.ROOT, n), ignoreCase = true) }) n++
        return "$c-%02d".format(java.util.Locale.ROOT, n)
    }

    /** Tools someone has to fetch or return: at a finished site, or hired in and due back. */
    fun forgotten(s: Shop): List<Tool> = s.tools.filter { t -> t.active && s.site(place(s, t.id))?.done == true }
    fun dueBack(s: Shop, today: Long): List<Tool> = s.tools.filter { it.active && it.hired && it.back in 1..today }
}
