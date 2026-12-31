package com.vstechlabs.crewroof.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.data.Pictures
import com.vstechlabs.crewroof.logic.Book
import com.vstechlabs.crewroof.logic.Measure
import com.vstechlabs.crewroof.logic.Office
import com.vstechlabs.crewroof.logic.Rate
import com.vstechlabs.crewroof.logic.Rupee
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Site
import com.vstechlabs.crewroof.logic.Tape
import com.vstechlabs.crewroof.logic.Units
import java.time.LocalDate
import kotlinx.coroutines.launch

/** "612 sq ft × ₹85", or only the rate while nothing is measured. */
@Composable
private fun rateLine(x: Rate): String {
    val area = Office.measured(x); val unit = word(x.unit)
    return when { x.rate == 0L -> stringResource(R.string.unpriced); x.unit == Units.LUMP -> stringResource(R.string.fixed_price); area == 0L -> stringResource(R.string.rate_per, Rupee.text(x.rate), unit); else -> Office.quantity(area) + " $unit × " + Rupee.text(x.rate) }
}

/** On the page of a site that is paid by its size: the agreed rates, what was measured, and telling the client. */
@Composable
fun MeasuredWork(app: App, shop: Shop, s: Site, today: LocalDate, nav: Nav) = Column {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val settings by app.prefs.settings.collectAsStateWithLifecycle()
    val rates = Office.rates(shop, s.id)
    SectionLabel(stringResource(R.string.measured_work))
    rates.forEach { x ->
        CardRow(x.name, rateLine(x), { if (x.unit == Units.LUMP || x.rate == 0L) nav.go("editrate/${s.id}/${x.id}") else nav.go("measure/${x.id}") }) {
            if (Office.unready(x)) Tag(stringResource(if (x.rate == 0L) R.string.set_price else R.string.measure_it)) else Text(Rupee.text(Office.amount(x)), style = MaterialTheme.typography.titleSmall)
        }
    }
    SoftButton("+ " + stringResource(R.string.add_rate), Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { nav.go("editrate/${s.id}/0") }
    if (rates.any { !Office.unready(it) }) Panel(Modifier.padding(top = 10.dp)) {
        val price = Office.price(shop, s)
        if (price != null) Pair2(stringResource(if (Office.byTape(rates)) R.string.price_measured else R.string.total), Rupee.text(price), strong = true) else Text(stringResource(R.string.not_all_measured), style = MaterialTheme.typography.bodyMedium)
        if (price != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton(stringResource(R.string.tell_client), Modifier.weight(0.6f)) { Links.message(ctx, s.phone, measureMessage(SlipText.inLanguage(ctx, settings.paperLanguage), shop, s, price)) }
            SoftButton("PDF", Modifier.weight(0.4f)) {
                val text = PaperText.measured(SlipText.inLanguage(ctx, settings.paperLanguage), shop, s, today, price)
                scope.launch { if (!Pictures.shareFile(ctx, "measurements.pdf", "application/pdf") { SheetPaint.pdf(text, it) }) Toast.makeText(ctx, R.string.share_failed, Toast.LENGTH_LONG).show() }
            }
        }
    }
}

/** What was measured and what it comes to, as a message. [ctx] must already be in the client's language. */
fun measureMessage(ctx: Context, shop: Shop, s: Site, price: Long): String {
    val gst = Office.gst(shop, s.id)
    val all = Office.rates(shop, s.id); val tape = Office.byTape(all)
    val lines = all.map { x ->
        if (x.unit == Units.LUMP) "${x.name}: ${Rupee.text(x.rate)}" else "${x.name}: ${Office.quantity(Office.measured(x))} ${word(ctx, x.unit)} × ${Rupee.text(x.rate)} = ${Rupee.text(Office.amount(x))}"
    }
    val less = price - all.sumOf(Office::amount)
    val discount = if (less != 0L) ctx.getString(R.string.discount) + ": " + Rupee.text(less) else ""
    val total = ctx.getString(if (tape) R.string.price_measured else R.string.total) + ": " + Rupee.text(price) + if (gst > 0) " + GST $gst%" else ""
    return (listOf(ctx.getString(if (tape) R.string.measure_hello else R.string.price_hello, s.client)) + lines + discount + total + listOf(shop.name, shop.phone).filter { it.isNotEmpty() }.joinToString(", ")).filter { it.isNotEmpty() }.joinToString("\n")
}

/** One item of the work: a fixed price, or a rate and what it is measured in. */
@Composable
fun RateForm(app: App, shop: Shop, site: Long, id: Long, modifier: Modifier, nav: Nav) {
    val old = shop.rate(id)
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    var fixed by rememberSaveable { mutableStateOf(old?.unit == Units.LUMP) }
    var size by rememberSaveable { mutableStateOf(old?.unit?.takeIf { it != Units.LUMP } ?: Units.SQFT) }
    val unit = if (fixed) Units.LUMP else size
    var rate by rememberSaveable { mutableStateOf(old?.takeIf { it.rate > 0 }?.let { Rupee.typed(it.rate) } ?: "") }
    val paise = Rupee.parse(rate) ?: 0
    var sure by remember { mutableStateOf(false) }
    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(if (old == null) R.string.add_rate else R.string.edit), shop.site(site)?.title(), nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Field(stringResource(R.string.what_work), name) { name = it }
                Segments(listOf(true to stringResource(R.string.fixed_price), false to stringResource(R.string.by_measure)), fixed) { fixed = it }
                if (!fixed) UnitChoice(size, Units.ALL - Units.LUMP) { size = it }
                MoneyField(stringResource(if (fixed) R.string.amount else R.string.price_for_one), rate, last = true) { rate = it }
                if (old != null && old.unit != Units.LUMP && old.parts.isNotEmpty() && unit != old.unit) Text(stringResource(R.string.unit_clears), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (old != null) TextButton({ sure = true }, Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.delete)) }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), name.isNotBlank() && paise > 0) {
            app.store.update { Office.saveRate(it, Office.changeRate(it.rate(id) ?: Rate(0, site, "", unit, 0), name.trim(), unit, paise)) }
            nav.back()
        }
    }
    if (sure) Sure(stringResource(R.string.delete_name, name), null, stringResource(R.string.delete), { sure = false }) { nav.backTo("site/$site"); app.store.update { Office.removeRate(it, id) } }
}

/** The parts that were measured for one rate. */
@Composable
fun MeasureScreen(shop: Shop, id: Long, modifier: Modifier, nav: Nav) {
    val x = shop.rate(id) ?: return
    val unit = word(x.unit)
    Column(modifier) {
        ScreenTitle(x.name, shop.site(x.site)?.title(), nav::back) { RoundButton(Ic.EDIT, stringResource(R.string.edit)) { nav.go("editrate/${x.site}/$id") } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Hero {
                Figure(Rupee.text(Office.amount(x)), stringResource(R.string.rate_per, Rupee.text(x.rate), unit), Modifier, strong = true)
                Figure(Office.quantity(Office.measured(x)) + " " + unit, stringResource(R.string.measured), Modifier)
            }
            if (x.parts.isEmpty()) Empty(stringResource(R.string.no_parts))
            Column {
                x.parts.forEachIndexed { i, p ->
                    CardRow(p.name.ifEmpty { stringResource(if (p.off) R.string.take_off else R.string.part_no, i + 1) }, sizeText(p.size).ifEmpty { null }, { nav.go("part/$id/$i") }) {
                        Text((if (p.off) "−" else "") + Office.quantity(p.quantity) + " " + unit, style = MaterialTheme.typography.titleSmall, color = if (p.off) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        MainButton("+ " + stringResource(R.string.add_part), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) { nav.go("part/$id/-1") }
    }
}

/** One part: feet and inches for sq ft and running ft, a plain quantity for everything else. */
@Composable
fun PartForm(app: App, shop: Shop, id: Long, at: Int, modifier: Modifier, nav: Nav) {
    val x = shop.rate(id) ?: return
    val old = x.parts.getOrNull(at)
    val square = x.unit == Units.SQFT; val tape = square || x.unit == Units.RFT
    val f = Tape.split(old?.size.orEmpty(), square)
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    var off by rememberSaveable { mutableStateOf(old?.off ?: false) }
    var long by rememberSaveable { mutableStateOf(f.long) }
    var longIn by rememberSaveable { mutableStateOf(f.longIn) }
    var wide by rememberSaveable { mutableStateOf(f.wide) }
    var wideIn by rememberSaveable { mutableStateOf(f.wideIn) }
    var count by rememberSaveable { mutableStateOf(f.count) }
    var plain by rememberSaveable { mutableStateOf(old?.size ?: "") }
    val size = if (tape) Tape.join(Tape.Fields(long, longIn, wide, wideIn, count), square) else plain.trim()
    val quantity = Office.size(size) ?: 0
    val unit = word(x.unit)
    fun save() = app.store.update { Office.setPart(it, id, at, Measure(name.trim(), size, quantity, off)) }

    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(if (old == null) R.string.add_part else R.string.edit), x.name, nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Segments(listOf(false to stringResource(R.string.add_area), true to stringResource(R.string.take_off_area)), off) { off = it }
                Field(stringResource(R.string.part_name), name, hint = stringResource(R.string.part_name_hint)) { name = it }
                if (tape) {
                    Side(stringResource(R.string.length), long, longIn, { long = it }) { longIn = it }
                    if (square) Side(stringResource(R.string.width), wide, wideIn, { wide = it }) { wideIn = it }
                    Field(stringResource(R.string.how_many), count, type = KeyboardType.Number, last = true, hint = stringResource(R.string.how_many_hint)) { t -> count = t.filter { it in '0'..'9' }.take(4) }
                } else Field(stringResource(R.string.quantity), plain, last = true, type = KeyboardType.Decimal) { t -> plain = t.filter { it in '0'..'9' || it == '.' }.take(10) }
                Pair2(stringResource(R.string.measured), (if (off) "−" else "") + Office.quantity(quantity) + " " + unit, strong = true)
            }
            if (old != null) TextButton({ nav.back(); app.store.update { Office.removePart(it, id, at) } }, Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.remove)) }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
            if (old == null) SoftButton(stringResource(R.string.save_next), Modifier.weight(0.5f), quantity > 0) { save(); name = ""; long = ""; longIn = ""; wide = ""; wideIn = ""; count = ""; plain = "" }
            MainButton(stringResource(R.string.save), Modifier.weight(0.5f), quantity > 0) { save(); nav.back() }
        }
    }
}

@Composable
private fun Side(name: String, feet: String, inch: String, onFeet: (String) -> Unit, onInch: (String) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
    fun clean(t: String, most: Int) = t.filter { it in '0'..'9' || it == '.' }.take(most)
    Field(stringResource(R.string.in_feet, name), feet, Modifier.weight(0.6f), KeyboardType.Decimal) { onFeet(clean(it, 8)) }
    // Twelve inches are a foot: the size stays empty until this is put right.
    Field(stringResource(R.string.in_inches), inch, Modifier.weight(0.4f), KeyboardType.Decimal, hint = if (feet.isNotEmpty() && (inch.toDoubleOrNull() ?: 0.0) >= 12) stringResource(R.string.under_twelve) else null) { onInch(clean(it, 5)) }
}

/** The usual units and one of the user's own. */
@Composable
fun UnitChoice(unit: String, all: List<String> = Units.ALL, onUnit: (String) -> Unit) {
    var own by rememberSaveable { mutableStateOf("") }
    Text(stringResource(R.string.unit), style = MaterialTheme.typography.titleSmall)
    Choices(Book.choices(all, unit).map { it to word(it) }, unit, onPick = onUnit)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(stringResource(R.string.own_unit), own, Modifier.weight(1f)) { own = it }
        RoundButton(Ic.TICK, stringResource(R.string.add_name, stringResource(R.string.own_unit)), MaterialTheme.colorScheme.primaryContainer, enabled = Book.entry(own).isNotEmpty()) { onUnit(Book.entry(own)); own = "" }
    }
}
