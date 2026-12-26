package com.vstechlabs.crewroof.logic

import java.math.BigDecimal
import java.math.RoundingMode

/** Reads and writes sizes as they come from a tape: 24, 24.5, 24' 6", and several of them with x between. */
object Tape {
    private const val NUMBER = "\\d{1,6}(?:\\.\\d{0,3})?"
    private val FEET = Regex("($NUMBER)\\s*(?:'|feet|ft)?")
    private val BOTH = Regex("($NUMBER)\\s*(?:'|feet|ft)\\s*(\\d{1,2}(?:\\.\\d{0,2})?)\\s*(?:\"|inch|in)?")
    private val INCHES = Regex("($NUMBER)\\s*(?:\"|inch|in)")
    private val TWELVE = BigDecimal(12)
    private val MOST = BigDecimal(9_999_999)

    private fun number(t: String) = t.trimEnd('.').toBigDecimal()
    private fun inches(t: String) = number(t).divide(TWELVE, 12, RoundingMode.HALF_UP)

    private fun tokens(typed: String) = typed.lowercase().replace('\u2019', '\'').replace('\u2032', '\'').replace('\u201d', '"').replace('\u2033', '"').replace("''", "\"").split('x', '\u00d7', '*').map { it.trim() }

    private fun feet(t: String): BigDecimal? {
        FEET.matchEntire(t)?.let { return number(it.groupValues[1]) }
        INCHES.matchEntire(t)?.let { return inches(it.groupValues[1]) }
        val m = BOTH.matchEntire(t) ?: return null
        // 24' 14" is a slip of the finger, not 25' 2".
        return if (number(m.groupValues[2]) >= TWELVE) null else number(m.groupValues[1]) + inches(m.groupValues[2])
    }

    /** "12 x 6", "24' 6\" x 14 x 2" or "72.5" as hundredths. Null when it isn't a size, or is too large to be one. */
    fun size(typed: String): Long? {
        val parts = tokens(typed)
        if (parts.size > 4) return null
        val n = parts.fold(BigDecimal.ONE) { a, p -> a * (feet(p) ?: return null) }.setScale(2, RoundingMode.HALF_UP)
        return if (n > MOST) null else n.movePointRight(2).toLong()
    }

    /** What the fields for one part hold: feet and inches of the length and the width, and how many of them. */
    data class Fields(val long: String = "", val longIn: String = "", val wide: String = "", val wideIn: String = "", val count: String = "")

    private fun one(feet: String, inch: String) = when { inch.isEmpty() || inch == "0" -> feet; feet.isEmpty() -> "$inch\""; else -> "$feet' $inch\"" }

    /** Empty while a side is missing. */
    fun join(f: Fields, square: Boolean): String {
        val sides = listOf(one(f.long, f.longIn)) + if (square) listOf(one(f.wide, f.wideIn)) else emptyList()
        return if (sides.any { it.isEmpty() }) "" else (sides + listOf(f.count).filter { it.isNotEmpty() && it != "1" }).joinToString(" x ")
    }

    fun split(size: String, square: Boolean): Fields {
        val t = tokens(size)
        fun side(n: Int): Pair<String, String> {
            val x = t.getOrElse(n) { "" }
            BOTH.matchEntire(x)?.let { return it.groupValues[1] to it.groupValues[2] }
            INCHES.matchEntire(x)?.let { return "" to it.groupValues[1] }
            return (FEET.matchEntire(x)?.groupValues?.get(1) ?: "") to ""
        }
        val a = side(0); val b = if (square) side(1) else "" to ""
        return Fields(a.first, a.second, b.first, b.second, t.getOrElse(if (square) 2 else 1) { "" })
    }
}
