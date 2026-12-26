package com.vstechlabs.crewroof.logic

/** Money as people write it here: ₹1,85,000 and ₹387.50. */
object Rupee {
    const val MAX = 99_99_99_999_00L

    fun text(paise: Long): String = (if (paise < 0) "−₹" else "₹") + plain(paise)

    /** Without the sign. Paise are shown only when there are some. */
    fun plain(paise: Long): String {
        val p = Math.abs(paise)
        val rest = p % 100
        return group((p / 100).toString()) + if (rest == 0L) "" else ".%02d".format(java.util.Locale.ROOT, rest)
    }

    fun group(digits: String): String {
        if (digits.length <= 3) return digits
        return digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + digits.takeLast(3)
    }

    /** Null when it isn't an amount. */
    fun parse(typed: String): Long? {
        val m = Regex("(\\d{1,9})(?:\\.(\\d{0,2}))?").matchEntire(typed.trim()) ?: return null
        return m.groupValues[1].toLong() * 100 + m.groupValues[2].padEnd(2, '0').toLong()
    }

    /** What a field may hold while typing. */
    fun clean(typed: String): String {
        val t = typed.filter { it in '0'..'9' || it == '.' }
        val whole = t.substringBefore('.').trimStart('0').ifEmpty { if (t.startsWith("0")) "0" else "" }.take(9)
        return if ('.' in t) whole.ifEmpty { "0" } + "." + t.substringAfter('.').filter { it != '.' }.take(2) else whole
    }

    /** What a field starts with for an amount already saved. */
    fun typed(paise: Long): String = if (paise % 100 == 0L) (paise / 100).toString() else "%d.%02d".format(java.util.Locale.ROOT, paise / 100, paise % 100)
}

/** Hours and days as short text, the same in both languages. */
object Span {
    private fun trim(n: Long, d: Long): String {
        val whole = n / d; val r = n % d
        return when {
            r == 0L -> "$whole"
            r * 2 == d -> (if (whole == 0L) "" else "$whole") + "½"
            r * 4 == d -> (if (whole == 0L) "" else "$whole") + "¼"
            r * 4 == d * 3 -> (if (whole == 0L) "" else "$whole") + "¾"
            else -> java.math.BigDecimal(n).divide(java.math.BigDecimal(d), 2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        }
    }

    fun hours(minutes: Int): String = trim(minutes.toLong(), 60)
    fun days(minutes: Int, full: Int): String = trim(minutes.toLong(), full.coerceAtLeast(1).toLong())
}
