package com.vstechlabs.crewroof.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.logic.Office
import com.vstechlabs.crewroof.logic.Paper
import com.vstechlabs.crewroof.logic.PaperKind
import com.vstechlabs.crewroof.logic.Rupee
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Site
import com.vstechlabs.crewroof.logic.Units
import java.io.OutputStream
import java.time.LocalDate

/** The words and figures of a quotation or bill, in the language of the client. */
class PaperText(
    val shop: List<String>, val title: String, val number: String, val date: String, val client: List<String>, val heads: List<String>,
    val rows: List<Row>, val sums: List<Pair<String, String>>, val total: Pair<String, String>, val after: List<Pair<String, String>>, val foot: List<String>,
) {
    class Row(val name: String, val detail: String, val amount: String)

    fun describe() = (listOf(title, number, date) + client + rows.map { "${it.name}: ${it.amount}" } + "${total.first}: ${total.second}").joinToString(". ")

    companion object {
        /** [ctx] must already be in the wanted language. */
        fun of(ctx: Context, s: Shop, p: Paper): PaperText {
            val l = ctx.resources.configuration.locales[0]; val x = Office.sum(p)
            fun t(id: Int, vararg a: Any) = ctx.getString(id, *a)
            val bill = p.kind == PaperKind.BILL
            val got = if (bill && p.site != 0L) s.receipts.filter { it.site == p.site }.sumOf { it.amount } else 0
            // Several bills for one site share its payments, so the balance is only shown when there is one.
            val alone = s.papers.count { it.kind == PaperKind.BILL && it.site == p.site } == 1
            val open = p.items.any(Office::open)
            return PaperText(
                head(ctx, s),
                t(if (bill) R.string.bill else R.string.quotation), p.code, day(p.date).text(l, "d MMM yyyy"), listOf(p.client, p.place).filter { it.isNotEmpty() },
                listOf(t(R.string.for_whom), t(R.string.work), t(R.string.amount)),
                p.items.map { i -> Row(i.name, if (i.unit == Units.LUMP) "" else if (Office.open(i)) t(R.string.rate_open, Rupee.text(i.rate), word(ctx, i.unit)) else quantityText(i, word(ctx, i.unit)) + " × " + Rupee.text(i.rate), if (Office.open(i)) "–" else Rupee.text(Office.amount(i))) },
                buildList {
                    if (x.discount > 0 || p.gst > 0 || x.rounding != 0L) add(t(R.string.subtotal) to Rupee.text(x.lines))
                    if (x.discount > 0) add(t(R.string.discount) to Rupee.text(-x.discount))
                    if (p.gst > 0) for (n in listOf("CGST", "SGST")) add("$n ${Office.quantity(p.gst * 50L)}%" to Rupee.text(x.halfTax))
                    if (x.rounding != 0L) add(t(R.string.round_off) to Rupee.text(x.rounding))
                },
                t(R.string.total) to if (open && x.total == 0L) t(R.string.after_measuring) else Rupee.text(x.total),
                if (got > 0 && alone) listOf(t(R.string.received) to Rupee.text(got), t(R.string.balance_due) to Rupee.text((x.total - got).coerceAtLeast(0))) else emptyList(),
                listOf(if (open && x.total > 0) t(R.string.open_note) else "", p.note, if (bill && s.payTo.isNotEmpty()) t(R.string.pay_to_line, s.payTo) else "", s.terms).filter { it.isNotEmpty() },
            )
        }

        private fun head(ctx: Context, s: Shop) = listOf(s.name.ifEmpty { ctx.getString(R.string.app_name) }, s.address, s.phone, if (s.gstin.isEmpty()) "" else "GSTIN ${s.gstin}").filter { it.isNotEmpty() }

        /** Every part that was measured at a site, so the client can check it with his own tape. */
        fun measured(ctx: Context, s: Shop, x: Site, today: LocalDate, price: Long): PaperText {
            fun t(id: Int, vararg a: Any) = ctx.getString(id, *a)
            val gst = Office.gst(s, x.id); val all = Office.rates(s, x.id); val sum = all.sumOf(Office::amount); val tape = Office.byTape(all)
            val rows = all.flatMap { r ->
                val unit = word(ctx, r.unit)
                if (r.unit == Units.LUMP) listOf(Row(r.name, "", Rupee.text(r.rate)))
                else r.parts.mapIndexed { i, p -> Row(p.name.ifEmpty { t(if (p.off) R.string.take_off else R.string.part_no, i + 1) }, sizeText(p.size), (if (p.off) "−" else "") + Office.quantity(p.quantity) + " $unit") } +
                    Row(t(R.string.rate_total, r.name), Office.quantity(Office.measured(r)) + " $unit × " + Rupee.text(r.rate), Rupee.text(Office.amount(r)))
            }
            return PaperText(
                head(ctx, s), t(if (tape) R.string.measurements else R.string.price), "", today.text(ctx.resources.configuration.locales[0], "d MMM yyyy"), listOf(x.client, x.place).filter { it.isNotEmpty() }, listOf(t(R.string.for_whom), t(R.string.work), t(R.string.amount)),
                rows, if (sum != price) listOf(t(R.string.discount) to Rupee.text(price - sum)) else emptyList(), t(if (tape) R.string.price_measured else R.string.total) to Rupee.text(price), emptyList(), listOf(if (gst > 0) t(R.string.gst_extra, gst) else "").filter { it.isNotEmpty() },
            )
        }
    }
}

/**
 * Paints a quotation or bill from top to bottom in pieces that are never cut: as one tall picture for a chat, or on A4 pages for a PDF.
 * Always the light look.
 */
object SheetPaint {
    const val WIDTH = 1080
    /** A4 has this height at that width. */
    const val PAGE = 1527
    private const val EDGE = 64f
    private const val INNER = WIDTH - 2 * EDGE
    private const val INK = 0xFF16202E.toInt(); private const val SOFT = 0xFF566272.toInt(); private const val AMBER = 0xFFF5A623.toInt(); private const val LINE = 0xFFDDE1E7.toInt()

    private class Piece(val height: Float, val gap: Boolean = false, val draw: (Canvas, Float) -> Unit)

    private fun paint(size: Float, colour: Int = INK, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = colour; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }

    private fun block(text: String, p: TextPaint, width: Float, right: Boolean = false) =
        StaticLayout.Builder.obtain(text, 0, text.length, p, width.toInt().coerceAtLeast(1)).setAlignment(if (right) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()

    private fun Canvas.put(b: StaticLayout, x: Float, y: Float) { save(); translate(x, y); b.draw(this); restore() }
    private fun Canvas.rule(y: Float, colour: Int = LINE, thick: Float = 3f) = drawLine(EDGE, y, WIDTH - EDGE, y, Paint().apply { color = colour; strokeWidth = thick })

    /** A name on the left that may take several lines, and a value on the right that never breaks. */
    private fun pair(name: String, value: String, p: TextPaint, gap: Float): Piece {
        val wide = p.measureText(value); val left = block(name, p, INNER - wide - 40); val right = block(value, p, wide + 4, right = true)
        return Piece(left.height + gap) { c, y -> c.put(left, EDGE, y + gap / 2); c.put(right, WIDTH - EDGE - wide - 4, y + gap / 2) }
    }

    private fun pieces(t: PaperText): List<Piece> = buildList {
        val name = block(t.shop[0], paint(46f, AMBER, bold = true), INNER); val about = block(t.shop.drop(1).joinToString("\n"), paint(28f, 0xFFD3D9E1.toInt()), INNER)
        val title = block(t.title, paint(52f, 0xFFFFFFFF.toInt(), bold = true), INNER * 0.55f); val number = block(listOf(t.number, t.date).filter { it.isNotEmpty() }.joinToString("\n"), paint(30f, 0xFFFFFFFF.toInt()), INNER * 0.42f, right = true)
        val top = 50f + name.height + 8 + about.height + 36; val head = top + maxOf(title.height, number.height) + 40
        add(Piece(head + 36) { c, y ->
            c.drawRect(0f, y, WIDTH.toFloat(), y + head, Paint().apply { color = INK })
            c.put(name, EDGE, y + 50); c.put(about, EDGE, y + 50 + name.height + 8); c.put(title, EDGE, y + top); c.put(number, WIDTH - EDGE - INNER * 0.42f, y + top + 4)
        })
        val small = block(t.heads[0], paint(28f, SOFT), INNER); val who = block(t.client.joinToString("\n"), paint(38f, bold = true), INNER)
        add(Piece(small.height + who.height + 44f) { c, y -> c.put(small, EDGE, y); c.put(who, EDGE, y + small.height + 6) })
        add(pair(t.heads[1], t.heads[2], paint(28f, SOFT, bold = true), 24f).let { h -> Piece(h.height) { c, y -> h.draw(c, y); c.rule(y + h.height, INK) } })
        for (r in t.rows) {
            val value = paint(36f, bold = true); val wide = value.measureText(r.amount); val amount = block(r.amount, value, wide + 4, right = true)
            val n = block(r.name, paint(36f), INNER - wide - 40); val d = if (r.detail.isEmpty()) null else block(r.detail, paint(28f, SOFT), INNER - wide - 40)
            val h = 22f + n.height + (if (d == null) 0f else 6f + d.height) + 22f
            add(Piece(h) { c, y -> c.put(n, EDGE, y + 22); d?.let { c.put(it, EDGE, y + 28 + n.height) }; c.put(amount, WIDTH - EDGE - wide - 4, y + 22); c.rule(y + h) })
        }
        add(Piece(20f, gap = true) { _, _ -> })
        t.sums.forEach { add(pair(it.first, it.second, paint(34f, SOFT), 20f)) }
        add(pair(t.total.first, t.total.second, paint(50f, bold = true), 30f))
        t.after.forEachIndexed { i, a -> add(pair(a.first, a.second, paint(36f, if (i == t.after.lastIndex) INK else SOFT, bold = i == t.after.lastIndex), 20f)) }
        if (t.foot.isNotEmpty()) add(Piece(30f, gap = true) { _, _ -> })
        t.foot.forEach { f -> val b = block(f, paint(30f, SOFT), INNER); add(Piece(b.height + 22f) { c, y -> c.put(b, EDGE, y + 11) }) }
        add(Piece(48f, gap = true) { _, _ -> })
    }

    fun bitmap(t: PaperText): Bitmap {
        val all = pieces(t)
        return Bitmap.createBitmap(WIDTH, all.sumOf { it.height.toDouble() }.toInt(), Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b); c.drawColor(0xFFFFFFFF.toInt()); var y = 0f
            all.forEach { it.draw(c, y); y += it.height }
        }
    }

    /** Which pieces go on which page. An empty space never begins one, or the last page could be blank. */
    private fun pages(t: PaperText): List<List<Piece>> {
        val out = arrayListOf(arrayListOf<Piece>()); var y = 0f
        for (p in pieces(t)) {
            if (p.gap && y + p.height > PAGE - 70) continue
            if (y + p.height > PAGE - 70 && out.last().isNotEmpty()) { out += arrayListOf<Piece>(); y = 60f }
            out.last() += p; y += p.height
        }
        return out
    }

    /** Draws each page on what [page] gives for it, and tells it when the page is done. */
    fun paginate(t: PaperText, page: (Int) -> Canvas, done: (Int) -> Unit) {
        val all = pages(t)
        all.forEachIndexed { n, list ->
            val c = page(n); var y = if (n == 0) 0f else 60f
            list.forEach { it.draw(c, y); y += it.height }
            if (all.size > 1) c.drawText("${n + 1} / ${all.size}", WIDTH - EDGE - 60, PAGE - 28f, paint(26f, SOFT))
            done(n)
        }
    }

    fun pdf(t: PaperText, out: OutputStream) {
        val doc = PdfDocument(); var open: PdfDocument.Page? = null
        try {
            paginate(t, { n -> doc.startPage(PdfDocument.PageInfo.Builder(595, 842, n + 1).create()).also { open = it }.canvas.apply { scale(595f / WIDTH, 595f / WIDTH) } }) { doc.finishPage(open) }
            doc.writeTo(out)
        } finally { doc.close() }
    }
}
