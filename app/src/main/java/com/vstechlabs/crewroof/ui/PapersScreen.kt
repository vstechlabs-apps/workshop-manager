package com.vstechlabs.crewroof.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.data.Pictures
import com.vstechlabs.crewroof.logic.Book
import com.vstechlabs.crewroof.logic.Item
import com.vstechlabs.crewroof.logic.Office
import com.vstechlabs.crewroof.logic.Paper
import com.vstechlabs.crewroof.logic.PaperKind
import com.vstechlabs.crewroof.logic.Rupee
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Units
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun Paper.title() = stringResource(if (kind == PaperKind.QUOTE) R.string.quote_no else R.string.bill_no, code)

val Paper.code get() = (if (kind == PaperKind.QUOTE) "Q-" else "B-") + "%04d".format(java.util.Locale.ROOT, number)

@Composable
fun PaperRow(p: Paper, nav: Nav) = CardRow(p.client.ifEmpty { "–" }, p.title() + " · " + day(p.date).text(locale(), "d MMM"), { nav.paper(p.id) }) {
    Column(horizontalAlignment = Alignment.End) {
        Text(Rupee.text(Office.sum(p).total), style = MaterialTheme.typography.titleSmall)
        if (p.kind == PaperKind.QUOTE && p.site != 0L) Text(stringResource(R.string.agreed), color = StatusColours(true).second, style = MaterialTheme.typography.labelMedium)
    }
}

/** All quotations and bills, newest first. */
@Composable
fun PapersScreen(shop: Shop, modifier: Modifier, nav: Nav) {
    var kind by rememberSaveable { mutableStateOf(PaperKind.QUOTE) }
    Column(modifier) {
        TabTitle(stringResource(R.string.papers), stringResource(R.string.new_quote), nav::back) { nav.editPaper() }
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) { Segments(listOf(PaperKind.QUOTE to stringResource(R.string.quotations), PaperKind.BILL to stringResource(R.string.bills)), kind) { kind = it } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            val list = shop.papers.filter { it.kind == kind }.sortedByDescending { it.number }
            if (list.isEmpty()) Empty(stringResource(if (kind == PaperKind.QUOTE) R.string.no_quotes else R.string.no_bills))
            list.forEach { PaperRow(it, nav) }
        }
    }
}

/** For whom, and when. A new one starts here; its lines follow. */
@Composable
fun PaperForm(app: App, shop: Shop, id: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    val old = shop.paper(id)
    var client by rememberSaveable { mutableStateOf(old?.client ?: "") }
    var place by rememberSaveable { mutableStateOf(old?.place ?: "") }
    var works by rememberSaveable { mutableStateOf(ArrayList(old?.works.orEmpty())) }
    var date by rememberSaveable { mutableLongStateOf(old?.date ?: today.toEpochDay()) }
    var calendar by remember { mutableStateOf(false) }
    Column(modifier.imePadding()) {
        ScreenTitle(if (old == null) stringResource(R.string.new_quote) else old.title(), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel { Field(stringResource(R.string.client), client) { client = it }; Field(stringResource(R.string.place), place, last = true) { place = it } }
            Panel { Text(stringResource(R.string.works_choose), style = MaterialTheme.typography.titleSmall); Several((shop.works + old?.works.orEmpty()).distinct().map { it to word(it) }, works) { works = ArrayList(it) } }
            CardRow(stringResource(R.string.date), day(date).text(locale(), "EEEE, d MMMM"), { calendar = true }) { Line(Ic.DATE, 22.dp, MaterialTheme.colorScheme.primary) }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), client.isNotBlank() && works.isNotEmpty()) {
            var made = 0L
            app.store.update { s ->
                if (old == null) made = s.nextId
                Office.save(s, (s.paper(id) ?: Paper(0, PaperKind.QUOTE, 0, "", "", "", 0)).copy(client = client.trim(), place = place.trim(), work = works.first(), more = works.drop(1), date = date))
            }
            if (old == null) nav.swap("paper/$made") else nav.back()
        }
    }
    if (calendar) PickDate(day(date), today, { calendar = false }) { date = it.toEpochDay() }
}

/** A quotation or bill: its lines, GST and discount, how it will look, and sending it. */
@Composable
fun PaperScreen(app: App, shop: Shop, id: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    val p = shop.paper(id) ?: return
    val ctx = LocalContext.current; val l = locale(); val scope = rememberCoroutineScope()
    val settings by app.prefs.settings.collectAsStateWithLifecycle()
    val x = Office.sum(p)
    var off by rememberSaveable { mutableStateOf(if (p.discount == 0L) "" else Rupee.typed(p.discount)) }
    var note by rememberSaveable { mutableStateOf(p.note) }
    var sure by remember { mutableStateOf(false) }
    val money = if (p.kind == PaperKind.BILL) remember(shop, p.site) { Office.site(shop, p.site, today.toEpochDay()) } else null
    val text = remember(p, shop, settings.paperLanguage, l) { PaperText.of(SlipText.inLanguage(ctx, settings.paperLanguage.ifEmpty { l.language }), shop, p) }
    val picture = remember(text) { SheetPaint.bitmap(text).asImageBitmap() }
    fun failed(ok: Boolean) { if (!ok) Toast.makeText(ctx, R.string.share_failed, Toast.LENGTH_LONG).show() }
    fun change(f: (Paper) -> Paper) = app.store.update { s -> s.paper(id)?.let { Office.save(s, f(it)) } ?: s }

    Column(modifier.imePadding()) {
        ScreenTitle(p.title(), p.client, nav::back) { RoundButton(Ic.EDIT, stringResource(R.string.edit)) { nav.editPaper(id) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 20.dp), Arrangement.spacedBy(12.dp)) {
            if (p.items.any { it.rate == 0L || (p.kind == PaperKind.BILL && Office.open(it)) }) Warning(stringResource(R.string.price_missing))
            Column {
                p.items.forEachIndexed { i, it -> CardRow(it.name.ifEmpty { "–" }, itemLine(it), { nav.item(id, i) }) { Text(if (Office.open(it)) "–" else Rupee.text(Office.amount(it)), style = MaterialTheme.typography.titleSmall) } }
                SoftButton("+ " + stringResource(R.string.add_line), Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { nav.item(id, -1) }
            }
            Panel {
                Text("GST", style = MaterialTheme.typography.titleSmall)
                Choices(Book.choices(listOf("0", "5", "18"), "${p.gst}").map { it to if (it == "0") stringResource(R.string.no_gst) else "$it%" }, "${p.gst}") { v -> change { it.copy(gst = v.toInt()) } }
                MoneyField(stringResource(R.string.discount), off) { t -> off = t; change { it.copy(discount = Rupee.parse(t) ?: 0) } }
                Field(stringResource(R.string.note), note, last = true) { t -> note = t; change { it.copy(note = t) } }
                Pair2(stringResource(R.string.total), Rupee.text(x.total), strong = true)
                if (money != null && p.site != 0L) Pair2(stringResource(R.string.received), Rupee.text(money.received))
            }
            if (p.kind == PaperKind.QUOTE) {
                if (p.site == 0L) SoftButton(stringResource(R.string.client_agreed), Modifier.fillMaxWidth().padding(horizontal = 16.dp), x.taxable > 0 || p.items.any(Office::open)) { app.store.update { Office.accept(it, id) }; app.store.shop.value.paper(id)?.let { nav.site(it.site) } }
                else if (shop.site(p.site) != null) SoftButton(stringResource(R.string.open_site), Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { nav.site(p.site) }
            }
            SectionLabel(stringResource(R.string.how_it_looks))
            Column(Modifier.padding(horizontal = 16.dp)) { Segments(listOf("en" to "English", "ml" to "മലയാളം"), settings.paperLanguage) { v -> app.prefs.update { it.copy(paperLanguage = v) } } }
            Image(picture, text.describe(), Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.FillWidth)
            TextButton({ sure = true }, Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.delete)) }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
            val ready = p.items.isNotEmpty()
            SoftButton(stringResource(R.string.as_picture), Modifier.weight(0.4f), ready) { scope.launch { failed(Pictures.shareFile(ctx, "${p.code}.png", "image/png") { SheetPaint.bitmap(text).compress(Bitmap.CompressFormat.PNG, 100, it) }) } }
            MainButton(stringResource(R.string.send_pdf), Modifier.weight(0.6f), ready) { scope.launch { failed(Pictures.shareFile(ctx, "${p.code}.pdf", "application/pdf") { SheetPaint.pdf(text, it) }) } }
        }
    }
    if (sure) Sure(stringResource(R.string.delete_name, p.title()), null, stringResource(R.string.delete), { sure = false }) { nav.back(); app.store.update { Office.delete(it, id) } }
}

/** How the amount of a line came about. */
@Composable
fun itemLine(i: Item): String = if (i.unit == Units.LUMP) word(i.unit) else if (Office.open(i)) stringResource(R.string.rate_open, Rupee.text(i.rate), word(i.unit)) else quantityText(i, word(i.unit)) + " × " + Rupee.text(i.rate)

/** "12 × 6 = 72 sq ft" when a size was typed, else "72 sq ft". */
fun quantityText(i: Item, unit: String): String = (if (i.size.any { it in "xX×*" }) sizeText(i.size) + " = " else "") + Office.quantity(i.quantity) + " " + unit

/** A typed size with proper times signs. */
fun sizeText(size: String): String = size.replace(Regex("\\s*[xX×*]\\s*"), " × ").trim()

/** One line: what, how much, and at what price. */
@Composable
fun ItemForm(app: App, shop: Shop, paper: Long, at: Int, modifier: Modifier, nav: Nav) {
    val old = shop.paper(paper)?.items?.getOrNull(at)
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    var unit by rememberSaveable { mutableStateOf(old?.unit ?: Units.SQFT) }
    var size by rememberSaveable { mutableStateOf(old?.size ?: "") }
    var rate by rememberSaveable { mutableStateOf(old?.takeIf { it.rate > 0 }?.let { Rupee.typed(it.rate) } ?: "") }
    /** Agreed by its rate now, measured when the work is done. Only a quotation can leave that open. */
    val quote = shop.paper(paper)?.kind == PaperKind.QUOTE
    var later by rememberSaveable { mutableStateOf(quote && old != null && Office.open(old)) }
    val lump = unit == Units.LUMP; val open = later && !lump
    val quantity = if (lump) 100L else if (open) 0L else Office.size(size)
    val paise = Rupee.parse(rate) ?: 0
    val item = Item(name.trim(), unit, if (lump || open) "" else size.trim(), quantity ?: 0, paise)
    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(R.string.line), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Field(stringResource(R.string.what_work), name) { name = it }
                val known = remember(shop.papers, name) { Office.known(shop, name) }
                if (known.isNotEmpty() && old == null) Choices(known.map { it to "${it.name} · ${Rupee.text(it.rate)}" }, null) { k -> name = k.name; unit = k.unit; rate = Rupee.typed(k.rate) }
            }
            Panel {
                UnitChoice(unit) { unit = it }
            }
            Panel {
                if (quote && !lump) Segments(listOf(false to stringResource(R.string.size_known), true to stringResource(R.string.measured_later)), later) { later = it }
                if (!lump && !open) Field(stringResource(R.string.quantity), size, hint = if (quantity != null && size.any { it in "xX×*" }) "= " + Office.quantity(quantity) + " " + word(unit) else stringResource(R.string.quantity_hint)) { size = it.take(40) }
                MoneyField(stringResource(if (lump) R.string.amount else R.string.price_for_one), rate, last = true) { rate = it }
                if (!open) Pair2(stringResource(R.string.amount), Rupee.text(Office.amount(item)), strong = true)
            }
            if (old != null) TextButton({ nav.back(); app.store.update { Office.removeItem(it, paper, at) } }, Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.remove_line)) }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), item.name.isNotEmpty() && (open || item.quantity > 0) && paise > 0) { app.store.update { Office.setItem(it, paper, at, item) }; nav.back() }
    }
}
