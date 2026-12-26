package com.vstechlabs.crewroof.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.logic.MoneyKind
import com.vstechlabs.crewroof.logic.Rupee
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Slip
import com.vstechlabs.crewroof.logic.Span
import java.io.OutputStream
import java.util.Locale

/** The words and numbers of a payslip, in the worker's language. */
class SlipText(val shop: String, val title: String, val who: String, val lines: List<Line>, val total: Line, val daysTitle: String, val days: List<Line>, val foot: String) {
    class Line(val name: String, val value: String, val minus: Boolean = false, val middle: String = "")

    fun describe() = (listOf(shop, title, who) + (lines + total).map { "${it.name}: ${it.value}" }).joinToString(". ")

    companion object {
        fun inLanguage(ctx: Context, tag: String): Context = if (tag.isEmpty()) ctx else ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })

        /** [ctx] must already be in the wanted language. */
        fun of(ctx: Context, shop: Shop, s: Slip): SlipText {
            val l = ctx.resources.configuration.locales[0]
            fun t(id: Int, vararg a: Any) = ctx.getString(id, *a)
            fun place(id: Long) = if (id == Shop.WORKSHOP) t(R.string.workshop) else shop.site(id)?.let { "${it.client} · ${word(ctx, it.work)}" } ?: "–"
            val lines = buildList {
                if (s.opening != 0L) add(Line(t(if (s.opening > 0) R.string.slip_before else R.string.slip_owed), Rupee.text(s.opening), s.opening < 0))
                s.work.forEach { add(Line(t(R.string.slip_days, Span.days(it.minutes, it.full), Rupee.text(it.rate)), Rupee.text(it.amount))) }
                s.overtime.forEach { add(Line(t(R.string.slip_ot, Span.hours(it.minutes), Rupee.text(it.rate)), Rupee.text(it.amount))) }
                s.money.sortedBy { listOf(MoneyKind.BONUS, MoneyKind.CUT, MoneyKind.ADVANCE, MoneyKind.PAID).indexOf(it.kind) }.forEach { m ->
                    val plus = m.kind == MoneyKind.BONUS
                    val what = listOf(t(m.kind.label), day(m.date).text(l, "d MMM"), m.note).filter { it.isNotEmpty() }.joinToString(" · ")
                    add(Line(what, Rupee.text(if (plus) m.amount else -m.amount), !plus))
                }
            }
            val total = when {
                s.closing < 0 -> Line(t(R.string.slip_next), Rupee.text(-s.closing), true)
                s.due > 0 -> Line(t(R.string.slip_due), Rupee.text(s.due))
                else -> Line(t(R.string.slip_settled), "✓")
            }
            val days = s.days.map { d ->
                Line(
                    day(d.date).text(l, "EEE d"), if (d.absent) "–" else Span.hours(d.minutes) + (if (d.otMinutes > 0) " + ${Span.hours(d.otMinutes)}" else "") + " h",
                    middle = if (d.absent) t(R.string.absent) else d.parts.map { place(it.site) }.distinct().joinToString(", "),
                )
            }
            return SlipText(
                shop.name.ifEmpty { t(R.string.app_name) }, t(R.string.payslip), "${s.worker.name} · ${word(ctx, s.worker.role)} · ${s.week.start.text(l, "d MMM")} – ${s.week.end.text(l, "d MMM yyyy")}",
                lines, total, t(R.string.day_by_day), days, listOf(shop.name, shop.phone).filter { it.isNotEmpty() }.joinToString(" · "),
            )
        }
    }
}

/** Paints a payslip. The screen, the shared picture and the PDF all come from here, so they can't differ. Always the light look. */
object SlipPaint {
    const val WIDTH = 1080
    private const val EDGE = 64f
    private const val ROW = 74f
    private const val HEAD = 300f

    fun height(t: SlipText): Int = (HEAD + 40 + t.lines.size * ROW + 150 + (if (t.days.isEmpty()) 0f else 80 + t.days.size * 62f) + 100).toInt()

    private fun paint(size: Float, color: Long, bold: Boolean = false, right: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color.toInt(); typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
    }

    /** A little smaller when it is long, and cut off only when that isn't enough. */
    private fun Canvas.fit(text: String, x: Float, y: Float, room: Float, p: TextPaint) {
        val wide = p.measureText(text)
        if (wide > room) p.textSize *= (room / wide).coerceAtLeast(0.7f)
        drawText(TextUtils.ellipsize(text, p, room, TextUtils.TruncateAt.END).toString(), x, y, p)
    }

    private fun Canvas.row(name: String, value: String, y: Float, left: TextPaint, right: TextPaint) {
        drawText(value, WIDTH - EDGE, y, right)
        fit(name, EDGE, y, WIDTH - 2 * EDGE - right.measureText(value) - 30, left)
    }

    fun draw(c: Canvas, t: SlipText) {
        val ink = 0xFF16202E; val soft = 0xFF566272; val red = 0xFFA1291C; val inner = WIDTH - 2 * EDGE
        c.drawColor(Color.WHITE)
        c.drawRect(0f, 0f, WIDTH.toFloat(), HEAD, Paint().apply { color = ink.toInt() })
        c.fit(t.shop, EDGE, 90f, inner, paint(42f, 0xFFF5A623, bold = true))
        c.fit(t.title, EDGE, 176f, inner, paint(66f, 0xFFFFFFFF, bold = true))
        c.fit(t.who, EDGE, 246f, inner, paint(38f, 0xFFD3D9E1))
        var y = HEAD + 80
        for (l in t.lines) { c.row(l.name, l.value, y, paint(38f, if (l.minus) red else ink), paint(40f, if (l.minus) red else ink, bold = true, right = true)); y += ROW }
        c.drawLine(EDGE, y - 30, WIDTH - EDGE, y - 30, Paint().apply { color = 0xFFC9CED6.toInt(); strokeWidth = 4f })
        y += 44
        c.row(t.total.name, t.total.value, y, paint(46f, if (t.total.minus) red else ink, bold = true), paint(56f, if (t.total.minus) red else ink, bold = true, right = true))
        y += 106
        if (t.days.isNotEmpty()) {
            c.fit(t.daysTitle, EDGE, y, inner, paint(34f, soft, bold = true)); y += 64
            for (d in t.days) {
                val value = paint(34f, ink, bold = true, right = true)
                c.drawText(d.value, WIDTH - EDGE, y, value)
                c.fit(d.name, EDGE, y, 190f, paint(34f, soft))
                c.fit(d.middle, EDGE + 210, y, inner - 230 - value.measureText(d.value), paint(34f, ink)); y += 62
            }
        }
        val h = height(t).toFloat()
        c.drawRect(0f, h - 76, WIDTH.toFloat(), h, Paint().apply { color = 0xFFF3F1EC.toInt() })
        c.fit(t.foot, EDGE, h - 28, inner, paint(30f, soft))
    }

    fun bitmap(t: SlipText): Bitmap = Bitmap.createBitmap(WIDTH, height(t), Bitmap.Config.ARGB_8888).also { draw(Canvas(it), t) }

    /** One page as wide as A4 and as long as the slip, so it fills a phone and prints on one sheet. */
    fun pdf(t: SlipText, out: OutputStream) {
        val k = 595f / WIDTH
        val doc = PdfDocument()
        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(595, (height(t) * k).toInt(), 1).create())
            page.canvas.scale(k, k); draw(page.canvas, t)
            doc.finishPage(page); doc.writeTo(out)
        } finally { doc.close() }
    }
}
