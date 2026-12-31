package com.vstechlabs.crewroof.logic

import java.time.DayOfWeek

/** All money is in paise and all dates are days since 1970, so nothing is ever rounded by accident. */

/**
 * Jobs of workers, and kinds of work (for sites and photos), are lists that each business changes as it likes. An entry is the user's own
 * text, or "@" and a code name for the ones the app brings along, which are shown in the language of the app. Code names are saved: never
 * rename one.
 */
object Role { const val WELDER = "@WELDER"; const val FABRICATOR = "@FABRICATOR"; const val HELPER = "@HELPER"; const val PAINTER = "@PAINTER"; const val WORKER = "@WORKER" }

object Work {
    const val GATE = "@GATE"; const val GRILL = "@GRILL"; const val CAR_PORCH = "@CAR_PORCH"; const val SHED = "@SHED"; const val ROOFING = "@ROOFING"
    const val RAILING = "@RAILING"; const val STAIRCASE = "@STAIRCASE"; const val NEW = "@NEW"; const val REPAIR = "@REPAIR"; const val OTHER = "@OTHER"
}

/** What a business does. It only fills in the first lists. Adding a trade is one more entry here, with its words. */
enum class Trade(val roles: List<String>, val works: List<String>) {
    WELDING(
        listOf(Role.WELDER, Role.FABRICATOR, Role.HELPER, Role.PAINTER),
        listOf(Work.GATE, Work.GRILL, Work.CAR_PORCH, Work.SHED, Work.ROOFING, Work.RAILING, Work.STAIRCASE, Work.OTHER),
    ),
    OTHER(listOf(Role.WORKER, Role.HELPER), listOf(Work.NEW, Work.REPAIR, Work.OTHER)),
}

data class Worker(val id: Long, val name: String, val role: String, val wage: Long, val ot: Long, val active: Boolean = true)

/**
 * [price] is what was agreed with the client before GST, 0 = not agreed. [rent] = tool rent goes on the client's bill: usual for labour-only
 * jobs, but the owner's choice for each site. [ended] = the day it was finished, after which no rent is counted; 0 = not finished.
 */
data class Site(
    val id: Long, val client: String, val work: String, val place: String = "", val note: String = "", val labourOnly: Boolean = false, val done: Boolean = false,
    val price: Long = 0, val rent: Boolean = labourOnly, val ended: Long = 0, val phone: String = "",
    /** The price comes from [Rate]s and what was measured, not from [price]. */
    val measured: Boolean = false,
    /** Other kinds of work at the same site, after [work]. */
    val more: List<String> = emptyList(),
) {
    val works get() = listOf(work) + more
}

/**
 * Something that goes from site to site. An own tool has a [rent] per day; one that is [hired] in has the [cost] per day that we pay, and
 * [back] is when it must be returned (0 = no date).
 */
data class Tool(
    val id: Long, val name: String, val code: String = "", val hired: Boolean = false, val rent: Long = 0, val cost: Long = 0, val back: Long = 0, val note: String = "", val active: Boolean = true,
)

/** A tool at a site, first and last day included; [to] 0 = still there. The rates are kept with it, as with a worker's day. */
data class Stay(val id: Long, val tool: Long, val site: Long, val from: Long, val to: Long, val rent: Long, val cost: Long)

/** Names are saved: never rename one. */
enum class SpendKind { MATERIAL, TRANSPORT, OTHER }

/** Money spent for a site. [billed] = the client pays it on top. [file] is a photo of the bill in the gallery folder, or empty. */
data class Spend(val id: Long, val site: Long, val kind: SpendKind, val date: Long, val name: String, val quantity: String, val amount: Long, val billed: Boolean, val file: String = "")

/** Money from the client. */
data class Receipt(val id: Long, val site: Long, val date: Long, val amount: Long, val note: String = "")

/** One length, or length x width, that was measured. [off] = taken off, such as an opening in a roof. */
data class Measure(val name: String, val size: String, val quantity: Long, val off: Boolean = false)

/** Work at a site that is paid by its size: the rate is agreed first, and the parts are measured when the work is done. */
data class Rate(val id: Long, val site: Long, val name: String, val unit: String, val rate: Long, val parts: List<Measure> = emptyList())

object Units {
    const val SQFT = "@SQFT"; const val RFT = "@RFT"; const val KG = "@KG"; const val ITEM = "@ITEM"; const val DAY = "@DAY"; const val LUMP = "@LUMP"
    val ALL = listOf(SQFT, RFT, KG, ITEM, DAY, LUMP)
}

/**
 * One line of a quotation or bill. A rate without a quantity = to be measured at the end.
 * [size] is what was typed, such as 12 x 6; [quantity] is in hundredths.
 */
data class Item(val name: String, val unit: String, val size: String, val quantity: Long, val rate: Long)

enum class PaperKind { QUOTE, BILL }

/** A quotation or a bill. It keeps its own lines, so one that was sent never changes by itself. [site] 0 = none yet. */
data class Paper(
    val id: Long, val kind: PaperKind, val number: Long, val client: String, val place: String, val work: String, val date: Long,
    val items: List<Item> = emptyList(), val gst: Int = 0, val discount: Long = 0, val note: String = "", val site: Long = 0, val more: List<String> = emptyList(),
) {
    val works get() = listOf(work) + more
}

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
data class Photo(val file: String, val work: String, val title: String, val date: Long)

enum class ChangeKind { DAY, MONEY, WAGE }

/** A correction, kept so nobody has to argue about what it was before. */
data class Change(val at: Long, val worker: Long, val date: Long, val kind: ChangeKind, val from: String, val to: String)

/** One business and all its records. */
data class Shop(
    val name: String = "", val phone: String = "", val payDay: DayOfWeek = DayOfWeek.SATURDAY, val full: Int = 480,
    val workers: List<Worker> = emptyList(), val sites: List<Site> = emptyList(), val days: List<Day> = emptyList(),
    val money: List<Money> = emptyList(), val photos: List<Photo> = emptyList(), val changes: List<Change> = emptyList(), val nextId: Long = 1,
    /** Null until the user has said what the business does. */
    val trade: Trade? = null, val roles: List<String> = Trade.OTHER.roles, val works: List<String> = Trade.OTHER.works,
    val tools: List<Tool> = emptyList(), val stays: List<Stay> = emptyList(), val spends: List<Spend> = emptyList(), val receipts: List<Receipt> = emptyList(), val papers: List<Paper> = emptyList(), val rates: List<Rate> = emptyList(),
    /** Parts of the app a business may not need. */
    val useTools: Boolean = true, val usePapers: Boolean = true,
    /** Added to what a hired-in tool costs: percent, or paise per day. */
    val marginPercent: Boolean = true, val margin: Long = 0,
    /** For quotations and bills. */
    val address: String = "", val gstin: String = "", val payTo: String = "", val terms: String = "",
) {
    val activeWorkers get() = workers.filter { it.active }
    fun worker(id: Long) = workers.find { it.id == id }
    fun tool(id: Long) = tools.find { it.id == id }
    fun rate(id: Long) = rates.find { it.id == id }
    fun paper(id: Long) = papers.find { it.id == id }
    /** Every picture that belongs to the records. */
    val files get() = photos.map { it.file } + spends.map { it.file }.filter { it.isNotEmpty() }
    fun site(id: Long) = sites.find { it.id == id }
    fun day(worker: Long, date: Long) = days.find { it.worker == worker && it.date == date }

    companion object {
        /** Stands for the workshop itself where a site is expected. */
        const val WORKSHOP = 0L
    }
}
