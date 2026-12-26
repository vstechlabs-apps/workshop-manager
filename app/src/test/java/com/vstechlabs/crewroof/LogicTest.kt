package com.vstechlabs.crewroof

import com.vstechlabs.crewroof.logic.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Random
import org.junit.Assert.*
import org.junit.Test

private fun day(d: Int, m: Int = 12) = LocalDate.of(2026, m, d).toEpochDay()
private val WEEK = Week(LocalDate.of(2026, 12, 26))
private const val NOW = 1_000_000_000L
private val RAJESH = Worker(1, "Rajesh", Role.WELDER, 1000_00, 130_00)
private val BIJU = Worker(2, "Biju", Role.HELPER, 800_00, 100_00)
private val BASE = Shop(workers = listOf(RAJESH, BIJU), sites = listOf(Site(3, "Thomas", Work.CAR_PORCH, "Aluva"), Site(4, "Joseph", Work.GATE)), nextId = 10)

class PayTest {
    /** The payslip in the mock-up: 5½ days, 2 hours overtime, 500 advance = 5,260. */
    private fun rajesh(): Shop {
        var s = BASE
        for ((d, site, ot) in listOf(Triple(21, 3L, 0), Triple(22, 3L, 60), Triple(23, 4L, 0), Triple(24, 4L, 0), Triple(26, 4L, 60)))
            s = Book.setDay(s, Book.newDay(s, 1, day(d), listOf(Part(site, 480, ot)))!!, NOW)
        s = Book.setDay(s, Book.newDay(s, 1, day(25), listOf(Part(Shop.WORKSHOP, 240)))!!, NOW)
        return Book.addMoney(s, 1, MoneyKind.ADVANCE, day(23), day(23), 500_00, "")
    }

    @Test fun payslipOfTheMockup() {
        val p = Pay.slip(rajesh(), RAJESH, WEEK)
        assertEquals(listOf(RateLine(2640, 480, 1000_00, 5500_00)), p.work); assertEquals("5½", Span.days(2640, 480))
        assertEquals(listOf(RateLine(120, 60, 130_00, 260_00)), p.overtime)
        assertEquals(5260_00L, p.closing); assertEquals(5260_00L, p.due); assertEquals(5760_00L, p.earned); assertFalse(p.settled)
    }

    @Test fun weekEndsOnPayDay() {
        for (d in 20..26) assertEquals(WEEK, Week.of(LocalDate.of(2026, 12, d), DayOfWeek.SATURDAY))
        assertEquals("Sunday's work is paid next Saturday", LocalDate.of(2027, 1, 2), Week.of(LocalDate.of(2026, 12, 27), DayOfWeek.SATURDAY).end)
        assertEquals(WEEK, WEEK.next().before()); assertEquals(7, WEEK.dates.count())
    }

    @Test fun payingSettlesTheWeekAndNothingIsPaidTwice() {
        val s = Book.payAll(rajesh(), listOf(1, 2, 99), WEEK, day(28))
        assertEquals("only who is owed something", 1, s.money.count { it.kind == MoneyKind.PAID })
        val p = Pay.slip(s, RAJESH, WEEK)
        assertEquals("paid on Monday, counted for Saturday", 5260_00L, p.paid); assertEquals(0L, p.due); assertTrue(p.settled)
        assertEquals(0L, Pay.slip(s, RAJESH, WEEK.next()).opening)
        assertEquals(s, Book.payAll(s, listOf(1), WEEK, day(28)))
    }

    @Test fun unpaidGoesToNextWeek() {
        val s = Book.addMoney(rajesh(), 1, MoneyKind.PAID, day(26), day(26), 5000_00, "")
        assertEquals(260_00L, Pay.slip(s, RAJESH, WEEK).due)
        val next = Pay.slip(s, RAJESH, WEEK.next()); assertEquals(260_00L, next.opening); assertEquals(260_00L, next.due)
        val all = Book.payAll(s, listOf(1), WEEK.next(), day(2, 1))
        assertEquals("the old week no longer asks for it", 0L, Pay.slip(all, RAJESH, WEEK).due); assertEquals(260_00L, Pay.slip(all, RAJESH, WEEK).closing)
    }

    @Test fun advanceBiggerThanTheWage() {
        var s = Book.assign(BASE, listOf(2), day(21), 3, NOW)
        s = Book.addMoney(s, 2, MoneyKind.ADVANCE, day(22), day(22), 1500_00, "hospital")
        val p = Pay.slip(s, BIJU, WEEK); assertEquals(-700_00L, p.closing); assertEquals(0L, p.due); assertTrue(p.settled)
        s = Book.assign(s, listOf(2), day(28), 3, NOW)
        assertEquals(-700_00L, Pay.slip(s, BIJU, WEEK.next()).opening); assertEquals(100_00L, Pay.slip(s, BIJU, WEEK.next()).due)
    }

    @Test fun bonusAndCut() {
        var s = Book.addMoney(BASE, 1, MoneyKind.BONUS, day(25), day(25), 1000_00, "Christmas")
        s = Book.addMoney(s, 1, MoneyKind.CUT, day(25), day(25), 200_00, "")
        assertEquals(800_00L, Pay.balance(s, 1)); assertEquals(s, Book.addMoney(s, 1, MoneyKind.BONUS, 0, 0, 0, ""))
    }

    @Test fun aRaiseLeavesCountedDaysAlone() {
        val s = Book.assign(BASE, listOf(1), day(21), 3, NOW)
        val up = RAJESH.copy(wage = 1100_00)
        val later = Book.saveWorker(s, up, NOW, day(22)); assertEquals(1000_00L, Pay.balance(later, 1)); assertEquals(ChangeKind.WAGE, later.changes.single().kind)
        assertEquals(1100_00L, Pay.balance(Book.saveWorker(s, up, NOW, day(22), from = day(20)), 1))
        val two = Pay.slip(Book.assign(later, listOf(1), day(22), 3, NOW), up, WEEK); assertEquals("a line for each rate", 2, two.work.size); assertEquals(2100_00L, two.closing)
    }

    @Test fun partsAlwaysAddUpToTheDay() {
        val r = Random(3)
        repeat(3000) {
            val d = Day(1, 0, r.nextInt(300_000).toLong(), r.nextInt(50_000).toLong(), listOf(480, 540, 450)[r.nextInt(3)], List(r.nextInt(4)) { Part(it.toLong(), r.nextInt(16) * 30, r.nextInt(6) * 30) })
            assertEquals(Pay.of(d), Pay.parts(d).sum())
        }
        assertEquals("half of 775", 387_50L, Pay.of(Day(1, 0, 775_00, 0, 480, listOf(Part(0, 240)))))
    }

    /** However the weeks are paid, the closing of one is the opening of the next, and the last closing is the whole balance. */
    @Test fun weeksAlwaysJoinUp() {
        val r = Random(5)
        repeat(200) {
            var s = BASE
            repeat(40) {
                val d = day(1) + r.nextInt(56)
                s = when (r.nextInt(5)) {
                    0, 1, 2 -> Book.setDay(s, Book.newDay(s, 1, d, listOf(Part(3, r.nextInt(17) * 30, r.nextInt(5) * 30)))!!, NOW)
                    3 -> Book.addMoney(s, 1, MoneyKind.entries[r.nextInt(3)], d, d, r.nextInt(100_000).toLong(), "")
                    else -> Book.payAll(s, listOf(1), Week.of(LocalDate.ofEpochDay(d), s.payDay), d)
                }
            }
            var w = Week.of(LocalDate.ofEpochDay(day(1)), s.payDay); var open = 0L
            repeat(10) {
                val p = Pay.slip(s, RAJESH, w)
                assertEquals(open, p.opening)
                assertEquals(p.closing, p.opening + p.earned + p.sum(MoneyKind.BONUS) - p.sum(MoneyKind.CUT) - p.sum(MoneyKind.ADVANCE) - p.paid)
                open = p.closing; w = w.next()
            }
            assertEquals(Pay.balance(s, 1), open)
        }
    }

    @Test fun monthAndSite() {
        val s = Book.assign(rajesh(), listOf(2), day(21), null, NOW)
        val t = Pay.month(s, 1, YearMonth.of(2026, 12)); assertEquals(5.5, t.dayCount, 0.0); assertEquals(120, t.otMinutes); assertEquals(5760_00L, t.earned); assertEquals(500_00L, t.advances)
        assertEquals(1, Pay.month(s, 2, YearMonth.of(2026, 12)).absent); assertEquals(0L, Pay.month(s, 1, YearMonth.of(2027, 1)).earned)
        assertEquals(2130_00L, Pay.labour(s, 3).single().cost); assertEquals(3130_00L, Pay.labour(s, 4).single().cost); assertEquals(0.5, Pay.labour(s, 0).single().dayCount, 0.0)
    }

    @Test fun peopleWhoLeftStayInOldWeeks() {
        val s = rajesh().let { x -> x.copy(workers = x.workers.map { it.copy(active = false) }) }
        assertEquals(listOf(1L), Pay.slips(s, WEEK).map { it.worker.id }); assertTrue(Pay.slips(s, WEEK.before()).isEmpty())
    }
}

class BookTest {
    @Test fun copyLastDay() {
        var s = Book.setDay(BASE, Book.newDay(BASE, 1, day(22), listOf(Part(3, 240, 120)))!!, NOW)
        s = Book.setDay(s, Book.newDay(s, 2, day(22), listOf(Part(4, 240), Part(0, 240, 60)))!!, NOW)
        s = Book.assign(s, listOf(1, 2), day(23), null, NOW)
        val c = Book.copyLast(s, day(24), NOW)
        assertEquals("a day when nobody worked is skipped", listOf(Part(3, 480)), c.day(1, day(24))!!.parts); assertEquals(listOf(Part(4, 240), Part(0, 240)), c.day(2, day(24))!!.parts)
        val done = Book.saveSite(s, s.site(3)!!.copy(done = true)); assertNull("not to a finished site", Book.copyLast(done, day(24), NOW).day(1, day(24)))
        val marked = Book.assign(s, listOf(1), day(24), null, NOW); assertTrue("never over what is marked", Book.copyLast(marked, day(24), NOW).day(1, day(24))!!.absent)
        assertEquals(BASE, Book.copyLast(BASE, day(24), NOW))
    }

    @Test fun historyOfCorrections() {
        var s = Book.assign(BASE, listOf(1), day(21), 3, NOW); assertTrue("the first mark is no correction", s.changes.isEmpty())
        val first = s.day(1, day(21))!!
        s = Book.setDay(s, first.copy(parts = listOf(Part(3, 480, 30))), NOW + 1); s = Book.setDay(s, first.copy(parts = listOf(Part(3, 480, 60))), NOW + 2)
        assertEquals("8 h · ₹1,000" to "8 h + 1 h OT · ₹1,130", s.changes.single().let { it.from to it.to })
        assertTrue("back to the start leaves nothing", Book.setDay(s, first, NOW + 3).changes.isEmpty())
        s = Book.clearDay(s, 1, day(21), NOW + 9_000_000); assertEquals(2, s.changes.size); assertEquals("–", s.changes[0].to); assertEquals(s, Book.clearDay(s, 1, day(21), NOW))
        s = Book.addMoney(s, 1, MoneyKind.ADVANCE, day(22), day(22), 500_00, " tea "); assertEquals("tea", s.money.single().note)
        s = Book.removeMoney(s, s.money.single().id, NOW); assertEquals("ADVANCE ₹500", s.changes[0].from); assertTrue(s.money.isEmpty()); assertEquals(s, Book.removeMoney(s, 77, NOW))
        assertEquals("0 h", Book.note(Day(1, 0, 1, 1, 480, emptyList())))
    }

    @Test fun workersAndSites() {
        var s = Book.saveWorker(Shop(), Worker(0, "Anil", Role.WORKER, 1, 1), NOW, 0); assertEquals(1L, s.workers.single().id)
        s = Book.saveSite(s, Site(0, "Mary", Work.GRILL)); assertEquals(2L, s.sites.single().id); assertEquals(3L, s.nextId)
        s = Book.saveWorker(s, s.workers[0].copy(name = "Anil K"), NOW, 0); assertEquals("Anil K", s.worker(1)!!.name); assertTrue(s.changes.isEmpty()); assertEquals(s, Book.saveWorker(s, Worker(50, "", Role.WORKER, 0, 0), NOW, 0))
        val used = Book.assign(s, listOf(1), 5, 2, NOW); assertEquals(used, Book.deleteWorker(used, 1)); assertEquals(used, Book.deleteSite(used, 2))
        assertTrue(Book.deleteWorker(s, 1).workers.isEmpty()); assertTrue(Book.deleteSite(s, 2).sites.isEmpty()); assertNull(Book.newDay(s, 9, 0, emptyList()))
        assertTrue(Book.open(s, 0)); assertTrue(Book.open(s, 2)); assertFalse(Book.open(s, 9))
    }

    @Test fun noMoreThanAFullDay() = assertEquals(listOf(Part(1, 300), Part(2, 180, 30), Part(3, 0)), Book.fit(listOf(Part(1, 300), Part(2, 300, 30), Part(3, 60)), 480))

    @Test fun findPhotos() {
        val p = listOf(Photo("a.jpg", Work.GATE, "Sliding gate MS", 1), Photo("b.jpg", Work.GATE, "Swing gate", 2), Photo("c.jpg", Work.GRILL, "Ring", 3))
        assertEquals(listOf("c.jpg", "b.jpg", "a.jpg"), Book.find(p, null, " ").map { it.file }); assertEquals(listOf("a.jpg"), Book.find(p, Work.GATE, "ms SLID").map { it.file }); assertTrue(Book.find(p, Work.GRILL, "gate").isEmpty())
    }
}

class ListsTest {
    @Test fun theTradeFillsTheListsOnce() {
        val s = Book.setTrade(Shop(), Trade.WELDING); assertEquals(Trade.WELDING.works, s.works); assertEquals(Trade.WELDING.roles, s.roles)
        val own = s.copy(roles = Book.addTo(s.roles, " @Polisher ")); assertEquals("Polisher", own.roles.last())
        val other = Book.setTrade(own, Trade.OTHER); assertEquals("changed lists stay", own.roles, other.roles); assertEquals(Trade.OTHER.works, other.works)
        assertEquals(own, Codec.decode(Codec.encode(own)))
    }

    @Test fun addAndRemove() {
        val l = listOf("Tiles", "@OTHER"); assertEquals(l, Book.addTo(l, "tiles")); assertEquals(l, Book.addTo(l, " @ ")); assertEquals(listOf("@OTHER"), Book.removeFrom(l, "Tiles")); assertEquals(listOf("A"), Book.removeFrom(listOf("A"), "A"))
        assertEquals(l + "Old", Book.choices(l, "Old")); assertEquals(l, Book.choices(l, "Tiles")); assertEquals(l, Book.choices(l, null))
    }
}

class DayEditTest {
    private val d = Day(1, 0, 1000_00, 130_00, 480, listOf(Part(3, 480)))

    @Test fun fullHalfAbsent() {
        assertEquals(240, DayEdit.whole(d, 0, half = true).minutes); assertTrue(DayEdit.absent(d).absent); assertEquals(listOf(Part(4, 480)), DayEdit.whole(DayEdit.absent(d), 4).parts)
        val two = DayEdit.split(d, 4); assertEquals(listOf(Part(3, 240), Part(4, 240)), two.parts); assertEquals(listOf(Part(3, 240), Part(4, 0)), DayEdit.whole(two, 0, half = true).parts); assertEquals(two, DayEdit.whole(two, 0))
        assertEquals("free hours first", listOf(Part(3, 240), Part(0, 240)), DayEdit.split(DayEdit.whole(d, 0, true), 0).parts); assertEquals(DayEdit.absent(d), DayEdit.split(DayEdit.absent(d), 3))
    }

    @Test fun steps() {
        assertEquals("never above a full day", d, DayEdit.hours(d, 0, 30)); assertEquals(450, DayEdit.hours(d, 0, -30).minutes); assertEquals(60, DayEdit.overtime(DayEdit.overtime(d, 0, 30), 0, 30).otMinutes); assertEquals(d, DayEdit.overtime(d, 0, -30))
        val one = d.copy(parts = listOf(Part(3, 30))); assertEquals("a day never becomes empty", one, DayEdit.hours(one, 0, -30)); assertEquals(d, DayEdit.hours(d, 5, 30))
        val ot = d.copy(parts = listOf(Part(3, 0, 30))); assertEquals(ot, DayEdit.overtime(ot, 0, -30)); assertEquals(4L, DayEdit.place(d, 0, 4).parts[0].site)
    }

    @Test fun removeGivesTheHoursBack() {
        val two = DayEdit.split(d, 4); assertEquals(listOf(Part(3, 480)), DayEdit.remove(two, 1).parts); assertEquals(listOf(Part(4, 480)), DayEdit.remove(two, 0).parts); assertEquals(d, DayEdit.remove(d, 0)); assertEquals(two, DayEdit.remove(two, 7))
    }

    @Test fun anyTapsKeepADayPossible() {
        val r = Random(9); var x = d
        repeat(5000) {
            val i = r.nextInt(4); val by = if (r.nextBoolean()) 30 else -30
            x = when (r.nextInt(8)) { 0 -> DayEdit.whole(x, 0); 1 -> DayEdit.whole(x, 0, true); 2 -> DayEdit.absent(x); 3 -> DayEdit.hours(x, i, by); 4 -> DayEdit.overtime(x, i, by); 5 -> if (x.parts.size < 4) DayEdit.split(x, i.toLong()) else x; 6 -> DayEdit.remove(x, i); else -> DayEdit.place(x, i, 4) }
            assertTrue("$x", x.minutes in 0..480 && x.parts.all { it.minutes >= 0 && it.ot in 0..720 }); assertTrue(x.absent || x.minutes + x.otMinutes > 0); assertEquals(Pay.of(x), Pay.parts(x).sum())
        }
    }
}

class TextTest {
    @Test fun rupees() {
        assertEquals("₹1,85,000", Rupee.text(185000_00)); assertEquals("₹12,34,56,789", Rupee.text(123456789_00)); assertEquals("−₹387.50", Rupee.text(-387_50)); assertEquals("₹0", Rupee.text(0)); assertEquals("₹999", Rupee.text(999_00))
        assertEquals(1000_00L, Rupee.parse("1000")); assertEquals(387_50L, Rupee.parse("387.5")); assertEquals(5_05L, Rupee.parse("5.05")); assertEquals(5_00L, Rupee.parse("5.")); assertNull(Rupee.parse("")); assertNull(Rupee.parse("1,000"))
        for ((t, c) in listOf("0012" to "12", "0" to "0", "00" to "0", ".5" to "0.5", "1.234" to "1.23", "1.2.3" to "1.23", "₹1,500" to "1500", "" to "", "12345678901" to "123456789")) assertEquals(t, c, Rupee.clean(t))
        for (p in listOf(0L, 1L, 50L, 100_00L, 387_50L, 99_99_99_999_00L)) assertEquals(p, Rupee.parse(Rupee.typed(p)))
    }

    @Test fun spans() {
        assertEquals("8", Span.hours(480)); assertEquals("½", Span.hours(30)); assertEquals("2½", Span.hours(150)); assertEquals("1¼", Span.hours(75)); assertEquals("¾", Span.hours(45)); assertEquals("0.33", Span.hours(20))
        assertEquals("5½", Span.days(2640, 480)); assertEquals("0", Span.days(0, 480)); assertEquals("0.63", Span.days(300, 480))
    }

    @Test fun keyWords() { assertEquals(listOf("Sign on " to false, "white" to true), KeyWords.split("Sign on *white*")); assertEquals("a b", KeyWords.plain("a *b*")) }
}

class CodecTest {
    private val full: Shop = BASE.copy(name = "A\tB\\n \"വർക്സ്\"", phone = "00000", payDay = DayOfWeek.MONDAY, full = 540, photos = listOf(Photo("a-1.jpg", Work.GATE, "Sliding\nMS", 5)))
        .let { Book.assign(it, listOf(1, 2), 20000, 3, 1) }.let { Book.assign(it, listOf(1), 20000, null, 2) }
        .let { Book.setDay(it, Book.newDay(it, 2, 20001, listOf(Part(3, 240, 30), Part(0, 300)))!!, 3) }
        .let { Book.addMoney(it, 1, MoneyKind.CUT, 20000, 20005, 7, "x") }

    @Test fun roundTrip() { assertEquals(full, Codec.decode(Codec.encode(full))); assertEquals(Shop(), Codec.decode(Codec.encode(Shop()))) }

    /** Cut anywhere, or changed: never half of the records. */
    @Test fun damagedIsRefused() {
        val t = Codec.encode(full)
        for (i in 0 until t.length - 1) assertNull("cut at $i", Codec.decode(t.take(i)))
        for (bad in listOf("", "hello", "CREWROOF\t2\n", t.replace("a-1.jpg", "../x.jpg"), t.replace("\nG\t", "\nZ\t"), t.replace("MONDAY\t540", "MONDAY\t0"))) assertNull(bad.take(30), Codec.decode(bad))
    }

    @Test fun years() {
        val s = BASE.copy(days = (0 until 12_000).map { Day(it % 6L, it / 6L, 1000_00, 130_00, 480, listOf(Part(3, 480, 60))) })
        val at = System.nanoTime(); assertEquals(s, Codec.decode(Codec.encode(s))); assertTrue("six years of records are quick", System.nanoTime() - at < 2_000_000_000)
    }
}

class PaletteTest {
    /** Whoever adds a theme: every text has to stay readable, light and dark. */
    @Test fun allTextIsReadable() = Palette.entries.forEach { p -> for (dark in listOf(false, true)) {
        val s = p.shades(dark)
        fun ok(what: String, a: Int, b: Int, least: Double = 4.5) = Palette.contrast(a, b).let { assertTrue("$p dark=$dark $what ${"%.2f".format(it)}", it >= least) }
        for ((n, b) in listOf("back" to s.back, "card" to s.card, "tint" to s.tint)) { ok("ink on $n", s.ink, b); ok("soft on $n", s.soft, b); ok("main on $n", s.main, b) }
        ok("on main", s.onMain, s.main); ok("on hero", s.onHero, s.hero); ok("soft on hero", Palette.mix(s.hero, s.onHero, 0.8f), s.hero)
        ok("on accent", s.onAccent, s.accent); ok("accent on hero", s.accent, s.hero, 3.0)
    } }

    @Test fun themesDiffer() { assertEquals(Palette.entries.size, Palette.entries.map { it.main }.toSet().size) }
    @Test fun unknownNameGivesTheUsualOne() { assertEquals(Palette.STEEL, Palette.find(null)); assertEquals(Palette.PLUM, Palette.find("PLUM")) }
}
