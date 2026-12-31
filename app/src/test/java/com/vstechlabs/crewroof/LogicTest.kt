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

class YardTest {
    private val s = BASE.copy(tools = listOf(Tool(20, "Welding machine", "W-01", rent = 300_00), Tool(21, "Scaffolding", hired = true, cost = 400_00)), nextId = 30)
    private fun charged(x: Shop, tool: Long, until: Long) = x.stays.filter { it.tool == tool }.flatMap { y -> (y.from until y.from + Yard.days(x, y, until)).map { it to y.site } }

    @Test fun daysCountFirstAndLast() {
        var x = Yard.move(s, listOf(20), 3, day(1)); assertEquals(3L, Yard.place(x, 20)); assertEquals(12, Yard.days(x, x.stays[0], day(12)))
        x = Yard.move(x, listOf(20), Shop.WORKSHOP, day(6)); assertEquals("Monday to Saturday is six days", 6, Yard.days(x, x.stays[0], day(30))); assertEquals(0L, Yard.place(x, 20)); assertEquals(1, Yard.here(x, 0).count { it.id == 20L })
        val y = Yard.move(x, listOf(20), 4, day(6)); assertEquals("the day it goes on counts for the new site", 5, Yard.days(y, y.stays[0], day(30))); assertEquals(day(6), y.stays[1].from)
        assertEquals("fetched and brought back on one day", 1, Yard.move(x, listOf(20), 3, day(7)).stays.size)
        assertEquals("sent to the wrong site and corrected", listOf(4L), Yard.move(Yard.move(s, listOf(20), 3, day(1)), listOf(20), 4, day(1)).stays.map { it.site })
        assertEquals(x, Yard.move(x, listOf(20, 99), 0, day(8)))
    }

    @Test fun noRentAfterTheSiteIsFinished() {
        var x = Yard.move(s, listOf(20), 3, day(1)); x = Book.finish(x, 3, true, day(10)); assertEquals(10, Yard.days(x, x.stays[0], day(25))); assertEquals(listOf(20L), Yard.forgotten(x).map { it.id })
        x = Book.finish(x, 3, false, day(26)); assertEquals(25, Yard.days(x, x.stays[0], day(25))); assertTrue(Yard.forgotten(x).isEmpty()); assertEquals(x, Book.finish(x, 99, true, 1))
    }

    @Test fun hiredInWithMargin() {
        assertEquals("no margin unless the owner sets one", 400_00L, Yard.rent(s, s.tools[1])); assertEquals(440_00L, Yard.rent(s.copy(margin = 10), s.tools[1])); assertEquals(450_00L, Yard.rent(s.copy(marginPercent = false, margin = 50_00), s.tools[1])); assertEquals(300_00L, Yard.rent(s.copy(margin = 10), s.tools[0]))
        val x = Yard.move(s.copy(margin = 10), listOf(21), 3, day(1)); assertEquals(440_00L to 400_00L, x.stays[0].let { it.rent to it.cost })
        val due = s.copy(tools = listOf(s.tools[1].copy(back = day(5)))); assertTrue(Yard.dueBack(due, day(4)).isEmpty()); assertEquals(1, Yard.dueBack(due, day(5)).size)
    }

    @Test fun aNewRateLeavesCountedDaysAlone() {
        val x = Yard.move(s, listOf(20), 3, day(1)); val up = s.tools[0].copy(rent = 350_00)
        val y = Yard.saveTool(x, up, day(5)); assertEquals(listOf(4 to 300_00L, 6 to 350_00L), y.stays.map { Yard.days(y, it, day(10)) to it.rent })
        assertEquals("on the first day the stay itself changes", listOf(350_00L), Yard.saveTool(x, up, day(1)).stays.map { it.rent })
        val free = Yard.saveStay(x, x.stays[0].copy(rent = 0)); assertEquals("a site's own rate stays", listOf(0L), Yard.saveTool(free, up, day(5)).stays.map { it.rent })
        assertEquals(1, Yard.saveTool(x, s.tools[0].copy(name = "W"), day(5)).stays.size); assertEquals("sold", 0L, Yard.place(Yard.saveTool(x, s.tools[0].copy(active = false), day(5)), 20))
        assertEquals(x, Yard.saveStay(x, x.stays[0].copy(to = day(1) - 1))); assertEquals(x, Yard.saveTool(x, up.copy(id = 77), 0)); assertTrue(Yard.removeStay(x, x.stays[0].id).stays.isEmpty())
        assertEquals(x, Yard.delete(x, 20)); assertEquals(1, Yard.delete(s, 20).tools.size)
    }

    @Test fun codes() { assertEquals("W-02", Yard.code(s, "welder")); assertEquals("G-01", Yard.code(s, " grinder")); assertEquals("T-01", Yard.code(s, "ഗ്രൈൻഡർ")); assertEquals("T-01", Yard.code(s, "")) }

    /** Whatever is moved, on whatever day: no day of a tool is ever charged to two clients or twice, and it is always in one place. */
    @Test fun noDayIsChargedTwice() {
        val r = Random(11)
        repeat(500) {
            var x = s
            repeat(12) {
                val d = day(1) + r.nextInt(20)
                x = when (r.nextInt(6)) { 0 -> Yard.saveTool(x, x.tools[0].copy(rent = r.nextInt(9) * 100L), d); else -> Yard.move(x, listOf(20), listOf(0L, 3L, 4L)[r.nextInt(3)], d) }
                val c = charged(x, 20, day(25)).map { it.first }; assertEquals("${x.stays}", c.size, c.toSet().size); assertTrue(x.stays.count { it.tool == 20L && it.to == 0L } <= 1); assertTrue(x.stays.all { it.to == 0L || it.to >= it.from })
            }
        }
    }
}

class OfficeTest {
    private val gate = Item("Sliding gate, MS 80×40", Units.SQFT, "12 x 6", 7200, 650_00)
    /** The quotation in the mock-up. */
    private val quote = Paper(0, PaperKind.QUOTE, 0, "Mary", "Edappally", Work.GATE, day(20), listOf(gate, Item("Window grill", Units.SQFT, "48", 4800, 320_00), Item("Railing", Units.RFT, "22", 2200, 1100_00), Item("Motor", Units.ITEM, "1", 100, 4500_00), Item("Transport", Units.LUMP, "", 100, 1500_00)))
    private val words = Office.Words("Labour", { "Rent " + it.code }, "Car porch")

    @Test fun quotationOfTheMockup() {
        assertEquals(PaperSum(92360_00, 0, 92360_00, 0, 92360_00), Office.sum(quote)); assertEquals(46800_00L, Office.amount(gate))
        assertEquals(PaperSum(92360_00, 2360_00, 90000_00, 8100_00, 106200_00), Office.sum(quote.copy(gst = 18, discount = 2360_00)))
        assertEquals("never below nothing", 0L, Office.sum(quote.copy(discount = Rupee.MAX, gst = 18)).total)
        assertEquals("halves are equal", 3L, Office.sum(Paper(0, PaperKind.BILL, 0, "", "", "", 0, listOf(Item("", Units.LUMP, "", 100, 33)), gst = 18)).halfTax)
    }

    @Test fun sizes() {
        for ((t, n) in listOf("12 x 6" to 7200L, "12×6×2" to 14400L, "72.5" to 7250L, "2.5*4" to 1000L, "7." to 700L, "0.333x3" to 100L)) assertEquals(t, n, Office.size(t))
        for (bad in listOf("", "x", "12x", "a", "-4", "1x1x1x1x1", "999999x999999")) assertNull(bad, Office.size(bad))
        assertEquals("1,200.5", Office.quantity(120050)); assertEquals("72", Office.quantity(7200)); assertEquals("0.25", Office.quantity(25))
    }

    @Test fun fromQuotationToBill() {
        var s = Office.save(BASE, quote); s = Office.save(s, quote.copy(client = "B")); assertEquals(listOf(1L, 2L), s.papers.map { it.number })
        val id = s.papers[0].id; s = Office.setItem(s, id, 9, gate.copy(name = "Lock", rate = 100_00)); assertEquals(6, s.paper(id)!!.items.size); s = Office.setItem(s, id, 5, gate.copy(name = "Bolt")); assertEquals("Bolt", s.paper(id)!!.items[5].name); s = Office.removeItem(s, id, 5); assertEquals(quote.items, s.paper(id)!!.items)
        s = Office.save(s, s.paper(id)!!.copy(gst = 18)); s = Office.accept(s, id); val site = s.sites.last(); assertEquals(site.id, s.paper(id)!!.site); assertEquals(92360_00L, site.price); assertFalse("no rent on a quotation", site.rent); assertEquals("only once", s, Office.accept(s, id)); assertEquals(s, Office.accept(s, 999))
        s = Office.addSpend(s, Spend(0, site.id, SpendKind.MATERIAL, day(21), "Square tube", "14 lengths", 42800_00, false)); s = Office.addSpend(s, Spend(0, site.id, SpendKind.TRANSPORT, day(21), "Lorry", "", 1500_00, true)); s = Book.assign(s, listOf(1), day(21), site.id, NOW)
        s = Office.addReceipt(s, Receipt(0, site.id, day(20), 50000_00))
        val before = Office.site(s, site.id, day(26)); assertEquals(1000_00L + 42800_00 + 1500_00, before.spent); assertEquals(93860_00L, before.income); assertEquals(93860_00L - before.spent, before.profit); assertEquals(110755_00L - 50000_00, before.balance)
        val bill = Office.bill(s, site.id, day(26), words)!!; assertEquals(quote.items.size + 1, bill.items.size); assertEquals(18, bill.gst); assertEquals("Lorry", bill.items.last().name)
        s = Office.save(s, bill); assertEquals("bills have their own numbers", 1L, s.papers.last().number); assertEquals("the bill changes nothing", before, Office.site(s, site.id, day(26)))
        s = Book.saveSite(s, s.site(site.id)!!.copy(price = 95000_00)); assertEquals("a new price replaces the quotation's lines", listOf(95000_00L, 1500_00L), Office.bill(s, site.id, day(26), words)!!.items.map(Office::amount))
        assertFalse(Book.canDeleteSite(s, site.id)); assertEquals(listOf("Sliding gate, MS 80×40"), Office.known(s, "slid").map { it.name }); assertTrue(Office.known(s, "MOTOR").isEmpty()); assertEquals(2, Office.delete(s, id).papers.size)
        s = Office.removeSpend(s, s.spends[0].id); s = Office.removeReceipt(s, s.receipts[0].id); assertEquals(1 to 0, s.spends.size to s.receipts.size); s = Office.addSpend(s, s.spends[0].copy(amount = 5)); assertEquals(5L, s.spends.single().amount)
    }

    /** Vishnu's rule: rent is for labour-only jobs, and each site can include it or not. */
    @Test fun rentOnlyWhereItIsWanted() {
        val base = BASE.copy(tools = listOf(Tool(20, "Welder", "W-01", rent = 300_00), Tool(21, "Ladder", "L-01", hired = true, cost = 100_00)), sites = listOf(Site(3, "Thomas", Work.CAR_PORCH), Site(4, "Joseph", Work.GATE, labourOnly = true)))
        assertEquals(listOf(false, true), base.sites.map { it.rent })
        for (id in listOf(3L, 4L)) {
            var s = Yard.move(base, listOf(20, 21), id, day(21)); s = Book.setDay(s, Book.newDay(s, 1, day(21), listOf(Part(id, 240)))!!, NOW)
            val b = Office.bill(s, id, day(24), words)!!
            assertEquals(if (id == 4L) listOf("Labour", "Rent W-01", "Rent L-01") else listOf("Labour"), b.items.map { it.name }); assertEquals("the owner fills in his price", 0L, b.items[0].rate); assertEquals(50L, b.items[0].quantity)
            val sum = Office.site(s, id, day(24)); assertEquals(if (id == 4L) 1600_00L else 0L, sum.rent); assertEquals("hire is our cost either way", 400_00L, sum.hire); assertNull("no price yet", sum.profit)
            val flipped = Book.saveSite(s, s.site(id)!!.let { it.copy(rent = !it.rent) }); assertEquals(if (id == 4L) 0L else 1600_00L, Office.site(flipped, id, day(24)).rent)
        }
        assertNull(Office.bill(base, 99, 0, words)); assertEquals(0L, Office.site(base, 99, 0).spent); assertTrue(Office.bill(base, 3, 0, words)!!.items.isEmpty())
    }
}

class TapeTest {
    @Test fun feetAndInches() {
        for ((t, n) in listOf("24' 6\" x 14" to 34300L, "24'6 x 14' 0\"" to 34300L, "24 ft 6 in x 10ft" to 24500L, "24\u2019 6\u201d x 2" to 4900L, "6\" x 10" to 500L, "10'4\" x 3" to 3100L, "10' 4'' x 3" to 3100L, "24.5 x 14 x 2" to 68600L, "7'" to 700L, "2 feet 3 inch" to 225L)) assertEquals(t, n, Tape.size(t))
        for (bad in listOf("24' 14\"", "' x 3", "24' 6\" x", "6\" 24'", "ft", "24 6")) assertNull(bad, Tape.size(bad))
    }

    @Test fun fieldsAndBack() {
        for (square in listOf(true, false)) for (f in listOf(Tape.Fields("24", "6", "14", "", "2"), Tape.Fields("24", "", "14", "3", ""), Tape.Fields("", "9", "1.5", "", "10"))) {
            val g = if (square) f else f.copy(wide = "", wideIn = ""); val t = Tape.join(g, square); assertNotNull(t, Tape.size(t)); assertEquals(t, g, Tape.split(t, square))
        }
        assertEquals("a side is missing", "", Tape.join(Tape.Fields("24"), true)); assertEquals("24", Tape.join(Tape.Fields("24", "0", count = "1"), false)); assertEquals(Tape.Fields(), Tape.split("", true)); assertEquals("12", Tape.split("12 x 6", true).long)
    }
}

/** Several kinds of work at one site, and one worker at several sites. */
class SeveralTest {
    private val words = Office.Words("Labour", { it.code }, "Gate, Roofing")
    private val base = BASE.copy(sites = BASE.sites + Site(5, "Mary", Work.GATE, measured = true, more = listOf(Work.ROOFING)))

    @Test fun sharedDay() {
        assertEquals(listOf(Part(3, 240), Part(4, 240)), Book.share(listOf(3, 4), 480)); assertEquals("the rest goes to the first", listOf(180, 150, 150), Book.share(listOf(3, 4, 0), 480).map { it.minutes }); assertTrue(Book.share(emptyList(), 480).isEmpty())
        val s = Book.assignShared(BASE, listOf(1, 2, 99), day(21), listOf(3, 0), NOW); assertEquals(2, s.days.size); assertEquals(listOf(Part(3, 240), Part(0, 240)), s.day(1, day(21))!!.parts)
        assertEquals("the same wage as a day at one place", Pay.of(Book.assign(BASE, listOf(1), day(21), 3, NOW).days[0]), Pay.of(s.day(1, day(21))!!))
    }

    @Test fun itemsWithTheirOwnPrices() {
        var s = Office.plan(base, 5, listOf("Gate", "Roofing")); assertEquals(listOf("Gate" to Units.LUMP, "Roofing" to Units.LUMP), s.rates.map { it.name to it.unit }); assertNull("no prices yet", Office.price(s, s.site(5)!!)); assertTrue(Office.rates(s, 5).all(Office::unready))
        s = Office.saveRate(s, s.rates[0].copy(rate = 46800_00)); assertNull("one is still open", Office.price(s, s.site(5)!!)); assertFalse(Office.byTape(s.rates))
        s = Office.saveRate(s, Office.changeRate(s.rates[1], "Roofing", Units.SQFT, 85_00)); assertTrue(Office.byTape(s.rates)); s = Office.setPart(s, s.rates[1].id, -1, Measure("", "10 x 10", 100_00)); assertEquals(46800_00L + 8500_00, Office.price(s, s.site(5)!!))
        val b = Office.bill(s, 5, day(2), words)!!; assertEquals(listOf("Gate", "Roofing"), b.items.map { it.name }); assertEquals(s.site(5)!!.works, b.works); assertEquals(Office.price(s, s.site(5)!!), Office.sum(b).total)
    }

    @Test fun itemsFollowTheKindsOfWork() {
        var s = Office.plan(base, 5, listOf("Gate", "Roofing")); s = Office.saveRate(s, s.rates[0].copy(rate = 5_00))
        s = Office.plan(s, 5, listOf("Grill", "gate"), listOf("Gate", "Roofing")); assertEquals("a priced item stays, an empty one goes, none twice", listOf("Gate", "Grill"), s.rates.map { it.name }); assertEquals(s, Office.plan(s, 99, listOf("x")))
        assertEquals("a single work is usually measured", Units.SQFT, Office.plan(base.copy(sites = listOf(Site(5, "Mary", Work.ROOFING, measured = true))), 5, listOf("Roofing")).rates.single().unit)
    }

    @Test fun onePriceAndQuotation() {
        val one = base.copy(sites = listOf(Site(5, "Mary", Work.GATE, price = 9000_00, more = listOf(Work.ROOFING)))); assertEquals(listOf("Gate, Roofing"), Office.bill(one, 5, day(2), words)!!.items.map { it.name })
        var s = Office.save(BASE, Paper(0, PaperKind.QUOTE, 0, "Asha", "", Work.GATE, day(1), listOf(Item("Gate", Units.LUMP, "", 100, 1_00)), more = listOf(Work.GRILL))); s = Office.accept(s, s.papers[0].id); assertEquals(listOf(Work.GATE, Work.GRILL), s.sites.last().works); assertEquals(s, Codec.decode(Codec.encode(s)))
    }
}

/** Vishnu's example: a roof at so much per sq ft, measured when the work is done. */
class MeasuredWorkTest {
    private val roof = BASE.let { b -> b.copy(sites = b.sites + Site(5, "Mary", "Roofing", measured = true)) }
    private val words = Office.Words("Labour", { it.code }, "Roofing")
    private fun part(name: String, size: String, off: Boolean = false) = Measure(name, size, Tape.size(size)!!, off)

    @Test fun roofFromRateToBill() {
        var s = Office.saveRate(roof, Rate(0, 5, "Roofing", Units.SQFT, 85_00)); val id = s.rates.single().id
        assertNull("not measured yet", Office.price(s, s.site(5)!!)); assertNull(Office.site(s, 5, day(1)).profit); assertTrue(Office.dues(s, day(1)).isEmpty())
        for (p in listOf(part("Front slope", "24 x 14"), part("Back slope", "24 x 12"), part("Opening", "4 x 3", off = true))) s = Office.setPart(s, id, -1, p)
        assertEquals(612_00L, Office.measured(s.rate(id)!!)); assertEquals(52020_00L, Office.price(s, s.site(5)!!))
        s = Office.addReceipt(s, Receipt(0, 5, day(1), 20000_00)); assertEquals(32020_00L, Office.site(s, 5, day(2)).balance)
        val b = Office.bill(s, 5, day(2), words)!!; assertEquals(listOf(Item("Roofing", Units.SQFT, "", 612_00, 85_00)), b.items); assertEquals(52020_00L, Office.sum(b).total)
        s = Office.setPart(s, id, 0, part("Front slope", "24' 6\" x 14")); assertEquals(619_00L, Office.measured(s.rate(id)!!)); s = Office.removePart(s, id, 2); assertEquals(631_00L, Office.measured(s.rate(id)!!))
        val two = Office.saveRate(s, Rate(0, 5, "Truss", Units.KG, 120_00)); assertNull("one of them is still open", Office.price(two, two.site(5)!!)); assertEquals(1, Office.removeRate(two, two.rates.last().id).rates.size)
        val lump = Office.saveRate(s, Rate(0, 5, "Transport", Units.LUMP, 1500_00)); assertEquals("a lump sum needs no measuring", 631 * 85_00L + 1500_00, Office.price(lump, lump.site(5)!!))
        assertEquals(s, Office.setPart(s, 99, 0, part("", "1"))); assertEquals(s, Office.removePart(s, 99, 0)); assertEquals(lump, Codec.decode(Codec.encode(lump))); assertTrue(Book.deleteSite(two, 5).rates.isEmpty() || !Book.canDeleteSite(two, 5))
        assertEquals("fixed price: rates don't count", 7_00L, Office.price(s, s.site(5)!!.copy(measured = false, price = 7_00)))
    }

    @Test fun moreTakenOffThanThere() { val x = Rate(1, 5, "", Units.SQFT, 85_00, listOf(part("", "2 x 2"), part("", "3 x 3", off = true))); assertEquals(0L, Office.measured(x)); assertEquals(0L, Office.amount(x)) }

    @Test fun anotherUnitStartsAgain() { val x = Rate(1, 5, "A", Units.SQFT, 85_00, listOf(part("", "2 x 2"))); assertEquals(1, Office.changeRate(x, "B", Units.SQFT, 9).parts.size); assertTrue(Office.changeRate(x, "B", Units.KG, 9).parts.isEmpty()) }

    @Test fun quotationWithAnOpenLine() {
        val q = Paper(0, PaperKind.QUOTE, 0, "Asha", "", "Roofing", day(1), listOf(Item("Roofing", Units.SQFT, "", 0, 85_00), Item("Gate", Units.SQFT, "12 x 6", 7200, 650_00), Item("Transport", Units.LUMP, "", 100, 1500_00)), gst = 18, discount = 300_00)
        assertEquals("only what is known", 48000_00L, Office.sum(q).taxable)
        var s = Office.save(BASE, q); s = Office.accept(s, s.papers[0].id); val x = s.sites.last(); assertTrue(x.measured); assertEquals(3, Office.rates(s, x.id).size); assertNull(Office.price(s, x))
        s = Office.setPart(s, Office.rates(s, x.id)[0].id, -1, part("", "10 x 10")); assertEquals(8500_00L + 46800_00 + 1500_00 - 300_00, Office.price(s, x)); assertEquals(18, Office.gst(s, x.id))
        val b = Office.bill(s, x.id, day(5), words)!!; assertEquals(Office.price(s, x), Office.sum(b).taxable); assertEquals(18, b.gst)
        val before = Office.site(s, x.id, day(5)); assertEquals("the bill changes nothing", before, Office.site(Office.save(s, b), x.id, day(5)))
    }
}

class SummaryTest {
    private val s = Office.addReceipt(Office.addSpend(Yard.move(Book.assign(BASE.copy(tools = listOf(Tool(20, "Scaffolding", hired = true, cost = 100_00)), nextId = 30), listOf(1), day(30, 11), 3, NOW), listOf(20), 3, day(28, 11)), Spend(0, 3, SpendKind.MATERIAL, day(2), "Tube", "", 500_00, false)), Receipt(0, 3, day(3), 3000_00))
        .let { Book.assign(it, listOf(1, 2), day(1), 3, NOW) }.let { Book.addMoney(it, 2, MoneyKind.PAID, day(5), day(5), 800_00, "") }.let { Book.addMoney(it, 2, MoneyKind.BONUS, day(5), day(5), 9_00, "") }

    @Test fun aMonthHoldsOnlyItsOwnDays() {
        val dec = Office.period(s, day(1)..day(31), day(10)); assertEquals(1800_00L, dec.labour); assertEquals(500_00L, dec.materials); assertEquals("ten days of December", 1000_00L, dec.hire); assertEquals(3000_00L, dec.received); assertEquals(800_00L, dec.cash); assertEquals(-300_00L, dec.left)
        val nov = Office.period(s, day(1, 11)..day(30, 11), day(10)); assertEquals(1000_00L to 300_00L, nov.labour to nov.hire); assertEquals("months add up", Office.period(s, day(1, 11)..day(31), day(10)).spent, nov.spent + dec.spent)
        assertEquals(0L, Office.period(s, day(1, 1)..day(31, 1), day(10)).spent)
    }

    @Test fun duesAndFinishedJobs() {
        val p = Book.saveSite(Book.saveSite(s, s.site(3)!!.copy(price = 10000_00)), s.site(4)!!.copy(price = 9000_00)); assertEquals(listOf(4L to 9000_00L, 3L to 7000_00L), Office.dues(p, day(10)).map { it.first.id to it.second })
        assertFalse(Office.collectable(p, p.site(4)!!)); val done = Book.finish(p, 4, true, day(9)); assertTrue(Office.collectable(done, done.site(4)!!)); assertEquals(listOf(4L to 9000_00L), Office.finished(done, day(1)..day(31), day(10)).map { it.first.id to it.second }); assertTrue(Office.finished(done, day(1, 11)..day(30, 11), day(10)).isEmpty())
        assertTrue("paid in full", Office.dues(Office.addReceipt(p, Receipt(0, 4, day(5), 9000_00)), day(10)).none { it.first.id == 4L })
    }

    @Test fun fullRupees() {
        fun p(rate: Long) = Office.sum(Paper(0, PaperKind.BILL, 0, "", "", "", 0, listOf(Item("", Units.LUMP, "", 100, rate)), gst = 18))
        assertEquals(102495_00L to 20L, p(86860_00).let { it.total to it.rounding }); assertEquals(118_00L to 0L, p(100_00).let { it.total to it.rounding }); assertEquals(-18L, p(101_00).rounding)
        val r = Random(2); repeat(2000) { val x = p(r.nextInt(9_000_000).toLong()); assertEquals(0L, x.total % 100); assertTrue(Math.abs(x.rounding) <= 50); assertEquals(x.total, x.taxable + 2 * x.halfTax + x.rounding) }
    }

    @Test fun numbersForWhatsapp() {
        for ((t, n) in listOf("98765 43210" to "919876543210", "098765-43210" to "919876543210", "+91 98765 43210" to "919876543210", "919876543210" to "919876543210", "+971 50 123 4567" to "971501234567", "12345" to null, "" to null, "+1" to null)) assertEquals(t, n, Office.whatsapp(t))
    }

    @Test fun automaticCopies() {
        val names = (1..5).map { AutoNames.name(LocalDate.of(2026, 12, it)) } + listOf("mine.zip", "crewroof-2026-12-01.zip")
        assertEquals("crewroof-auto-2026-12-05.zip", AutoNames.newest(names)[0]); assertEquals(listOf("crewroof-auto-2026-12-02.zip", "crewroof-auto-2026-12-01.zip"), AutoNames.old(names)); assertTrue(AutoNames.old(names.take(3)).isEmpty())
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
        .copy(
            tools = listOf(Tool(50, "W", "W-01", true, 1, 2, 3, "n", false)), stays = listOf(Stay(51, 50, 3, 1, 2, 3, 4)), spends = listOf(Spend(52, 3, SpendKind.OTHER, 1, "a", "b", 2, true, "b-2.jpg"), Spend(53, 3, SpendKind.MATERIAL, 1, "", "", 0, false)), receipts = listOf(Receipt(54, 3, 1, 2, "x")), rates = listOf(Rate(57, 3, "r", Units.SQFT, 5, listOf(Measure("a", "1' 2\" x 3", 350), Measure("", "1", 100, true))), Rate(58, 3, "", "own", 0)),
            papers = listOf(Paper(55, PaperKind.QUOTE, 1, "c", "p", Work.GATE, 5, listOf(Item("i\t", Units.KG, "1x2", 200, 9), Item("j", "own unit", "", 100, 9)), 18, 4, "note", 3), Paper(56, PaperKind.BILL, 1, "", "", "", 0)),
            useTools = false, usePapers = false, marginPercent = false, margin = 5, address = "x\ny", gstin = "g", payTo = "u", terms = "t",
        )

    @Test fun roundTrip() { assertEquals(full, Codec.decode(Codec.encode(full))); assertEquals(Shop(), Codec.decode(Codec.encode(Shop()))) }

    /** Cut anywhere, or changed: never half of the records. */
    @Test fun damagedIsRefused() {
        val t = Codec.encode(full)
        for (i in 0 until t.length - 1) assertNull("cut at $i", Codec.decode(t.take(i)))
        for (bad in listOf("", "hello", "CREWROOF\t2\n", t.replace("a-1.jpg", "../x.jpg"), t.replace("\nG\t", "\nZ\t"), t.replace("MONDAY\t540", "MONDAY\t0"))) assertNull(bad.take(30), Codec.decode(bad))
    }

    /** Exactly as 0.1.0 wrote it. Such files and backups must open for ever. */
    @Test fun recordsOf010() {
        val old = "CREWROOF\t1\nS\tShop\t000\tSATURDAY\t480\t9\tWELDING\t@WELDER\\n@HELPER\t@GATE\nW\t1\tA\t@WELDER\t100000\t13000\t1\nP\t2\tT\t@GATE\tAluva\t\t0\t0\nP\t3\tJ\t@GATE\t\t\t1\t1\nD\t1\t20000\t100000\t13000\t480\t2:480:0\nM\t4\t1\tADVANCE\t20000\t20000\t500\t\nG\ta-1.jpg\t@GATE\tx\t5\nC\t1\t1\t20000\tDAY\ta\tb\nE\t8\n"
        val s = Codec.decode(old)!!; assertEquals(listOf(false, true), s.sites.map { it.rent }); assertTrue(s.useTools && s.usePapers); assertEquals(1000_00L, Pay.of(s.days.single())); assertEquals(s, Codec.decode(Codec.encode(s)))
        // 0.2.0 had no phone number of the client.
        val new = Codec.encode(BASE); assertEquals(BASE, Codec.decode(new.lines().joinToString("\n") { if (it.startsWith("P\t")) it.substringBeforeLast("\t").substringBeforeLast("\t").substringBeforeLast("\t") else it }))
        val phone = BASE.copy(sites = listOf(BASE.sites[0].copy(phone = "+91 0", measured = true, more = listOf("Gate")))); assertEquals(phone, Codec.decode(Codec.encode(phone)))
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
