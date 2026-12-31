package com.vstechlabs.crewroof.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.data.Pictures
import com.vstechlabs.crewroof.logic.Book
import com.vstechlabs.crewroof.logic.Office
import com.vstechlabs.crewroof.logic.Pay
import com.vstechlabs.crewroof.logic.Receipt
import com.vstechlabs.crewroof.logic.Rupee
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Site
import com.vstechlabs.crewroof.logic.SiteSum
import com.vstechlabs.crewroof.logic.Span
import com.vstechlabs.crewroof.logic.Spend
import com.vstechlabs.crewroof.logic.SpendKind
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

fun count(days: Double): String = ((days * 100).roundToInt() / 100.0).toString().removeSuffix(".0")

@Composable
fun SitesScreen(shop: Shop, modifier: Modifier, nav: Nav) {
    var done by rememberSaveable { mutableStateOf(false) }
    val today = currentDay().toEpochDay()
    val sums = remember(shop, today) { shop.sites.associate { it.id to Office.site(shop, it.id, today) } }
    Column(modifier) {
        TabTitle(stringResource(R.string.sites), stringResource(R.string.add_site)) { nav.editSite() }
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            Segments(listOf(false to stringResource(R.string.running), true to stringResource(R.string.finished)), done) { done = it }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            val list = shop.sites.filter { it.done == done }.sortedByDescending { it.id }
            if (list.isEmpty()) Empty(stringResource(if (done) R.string.no_finished else R.string.no_sites))
            list.forEach { s ->
                CardRow(s.title(), siteLine(s.place, sums.getValue(s.id)), { nav.site(s.id) }) {
                    Tag(stringResource(if (s.labourOnly) R.string.labour_only else R.string.quotation))
                }
            }
        }
    }
}

/** The place, and what matters most about the money: what the client still owes, else what was spent so far. */
@Composable
private fun siteLine(place: String, x: SiteSum): String {
    val owed = x.balance
    val money = if (owed != null && owed > 0) stringResource(R.string.client_owes, Rupee.text(owed)) else stringResource(R.string.spent) + " " + Rupee.text(x.spent)
    return listOf(place, money).filter { it.isNotEmpty() }.joinToString(" · ")
}

/** Everything about one job: what it costs and brings in, who and what is there, and what the client paid. */
@Composable
fun SiteScreen(app: App, shop: Shop, id: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    val s = shop.site(id) ?: return
    val ctx = LocalContext.current; val l = locale(); val now = today.toEpochDay()
    val x = remember(shop, id, now) { Office.site(shop, id, now) }
    val labour = remember(shop.days, id) { Pay.labour(shop, id) }
    var gone by remember { mutableStateOf<Receipt?>(null) }
    Column(modifier) {
        ScreenTitle(s.title(), s.place.ifEmpty { null }, nav::back) { RoundButton(Ic.EDIT, stringResource(R.string.edit)) { nav.editSite(id) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Hero {
                val profit = x.profit
                if (profit != null) Figure(Rupee.text(profit), stringResource(if (profit < 0) R.string.loss_so_far else R.string.profit_so_far), Modifier, strong = true)
                Row {
                    Figure(Rupee.text(x.spent), stringResource(R.string.spent), Modifier.weight(1f), strong = profit == null)
                    x.income?.let { Figure(Rupee.text(it), stringResource(R.string.income), Modifier.weight(1f)) }
                }
                if (x.income == null) Text(stringResource(if (!s.measured) R.string.no_price else if (Office.rates(shop, id).any { it.rate == 0L }) R.string.items_unpriced else R.string.not_measured), style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                Tag(stringResource(if (s.labourOnly) R.string.labour_only else R.string.quotation))
                if (s.done) Tag(stringResource(R.string.finished))
            }
            if (s.note.isNotEmpty()) Panel { Text(s.note) }

            if (s.measured) MeasuredWork(app, shop, s, today, nav)

            Panel {
                Text(stringResource(R.string.costs), style = MaterialTheme.typography.titleMedium)
                Pair2(stringResource(R.string.labour), Rupee.text(x.labour)); Pair2(stringResource(R.string.materials), Rupee.text(x.materials))
                if (x.transport > 0) Pair2(stringResource(R.string.transport), Rupee.text(x.transport))
                if (x.other > 0) Pair2(stringResource(R.string.other), Rupee.text(x.other))
                if (x.hire > 0) Pair2(stringResource(R.string.hire_cost), Rupee.text(x.hire))
            }

            Panel {
                Text(stringResource(R.string.client_money), style = MaterialTheme.typography.titleMedium)
                shop.receipts.filter { it.site == id }.sortedBy { it.date }.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(listOf(day(p.date).text(l), p.note).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(Rupee.text(p.amount), style = MaterialTheme.typography.titleSmall)
                        RoundButton(Ic.BIN, stringResource(R.string.remove_name, Rupee.text(p.amount)), MaterialTheme.colorScheme.primaryContainer) { gone = p }
                    }
                }
                x.clientTotal?.let { Pair2(stringResource(R.string.client_total), Rupee.text(it)) }
                Pair2(stringResource(R.string.received), Rupee.text(x.received))
                x.balance?.let { Pair2(stringResource(if (it < 0) R.string.paid_too_much else R.string.balance_due), Rupee.text(Math.abs(it)), strong = true, color = if (it > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
                if ((x.balance ?: 0) > 0) { val text = reminder(app, shop, s, x.balance ?: 0); SoftButton(stringResource(R.string.remind), Modifier.fillMaxWidth()) { Links.message(ctx, s.phone, text) } }
                SoftButton("+ " + stringResource(R.string.client_payment), Modifier.fillMaxWidth()) { nav.receipt(id) }
            }

            Column {
                SectionLabel(stringResource(R.string.materials_costs))
                shop.spends.filter { it.site == id }.sortedByDescending { it.date }.forEach { e ->
                    CardRow(e.name.ifEmpty { stringResource(e.kind.label) }, listOf(day(e.date).text(l), e.quantity, if (e.billed) stringResource(R.string.on_the_bill) else "").filter { it.isNotEmpty() }.joinToString(" · "), { nav.spend(id, e.id) }) {
                        Text(Rupee.text(e.amount), style = MaterialTheme.typography.titleSmall)
                    }
                }
                SoftButton("+ " + stringResource(R.string.add_spend), Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { nav.spend(id) }
            }

            if (shop.useTools) Column {
                SectionLabel(stringResource(R.string.tools))
                Panel {
                    Row(Modifier.fillMaxWidth().toggleable(s.rent, role = Role.Switch) { v -> app.store.update { Book.saveSite(it, s.copy(rent = v)) } }, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.rent_on_bill), style = MaterialTheme.typography.titleSmall)
                            Text(if (s.rent) stringResource(R.string.rent_so_far, Rupee.text(x.rent)) else stringResource(R.string.rent_off), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(s.rent, null)
                    }
                }
                Spacer(Modifier.height(10.dp))
                shop.stays.filter { it.site == id }.sortedByDescending { it.from }.forEach { y -> StayRow(shop, y, now, shop.tool(y.tool)?.title().orEmpty(), s.rent) { nav.stay(y.id) } }
                if (!s.done) SoftButton("+ " + stringResource(R.string.bring_tools), Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { nav.move(0, id) }
            }

            if (labour.isNotEmpty()) Column {
                SectionLabel(stringResource(R.string.labour))
                labour.forEach { w ->
                    CardRow(shop.worker(w.worker)?.name.orEmpty(), stringResource(R.string.days_n, count(w.dayCount)) + if (w.otMinutes > 0) " · ${Span.hours(w.otMinutes)} h " + stringResource(R.string.ot) else "") {
                        Text(Rupee.text(w.cost), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }

            if (shop.usePapers) Column {
                SectionLabel(stringResource(R.string.papers))
                shop.papers.filter { it.site == id }.forEach { PaperRow(it, nav) }
                SoftButton(stringResource(R.string.make_bill), Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    var made = 0L
                    app.store.update { a ->
                        val words = Office.Words(ctx.getString(R.string.labour), { t -> ctx.getString(R.string.rent_line, listOf(t.name, t.code).filter { it.isNotEmpty() }.joinToString(" ")) }, works(ctx, s))
                        Office.bill(a, id, now, words)?.let { made = a.nextId; Office.save(a, it) } ?: a
                    }
                    if (made != 0L) nav.paper(made)
                }
            }
            TextButton({ app.store.update { Book.finish(it, id, !s.done, now) } }, Modifier.padding(horizontal = 16.dp)) { Text(stringResource(if (s.done) R.string.open_again else R.string.finish_site)) }
        }
    }
    gone?.let { p -> Sure(stringResource(R.string.remove_payment, Rupee.text(p.amount)), null, stringResource(R.string.remove), { gone = null }) { app.store.update { Office.removeReceipt(it, p.id) } } }
}

@Composable
fun SiteForm(app: App, shop: Shop, id: Long, modifier: Modifier, nav: Nav) {
    val old = shop.site(id)
    var client by rememberSaveable { mutableStateOf(old?.client ?: "") }
    var place by rememberSaveable { mutableStateOf(old?.place ?: "") }
    var phone by rememberSaveable { mutableStateOf(old?.phone ?: "") }
    var note by rememberSaveable { mutableStateOf(old?.note ?: "") }
    var works by rememberSaveable { mutableStateOf(ArrayList(old?.works.orEmpty())) }
    val ctx = LocalContext.current
    var labour by rememberSaveable { mutableStateOf(old?.labourOnly ?: false) }
    var price by rememberSaveable { mutableStateOf(old?.price?.takeIf { it > 0 }?.let(Rupee::typed) ?: "") }
    var measured by rememberSaveable { mutableStateOf(old?.measured ?: false) }
    /** Null = as usual for the kind of job, until the owner decides otherwise. */
    var rent by rememberSaveable { mutableStateOf(old?.rent) }
    var sure by remember { mutableStateOf(false) }
    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(if (old == null) R.string.add_site else R.string.edit), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Field(stringResource(R.string.client), client) { client = it }
                Field(stringResource(R.string.place), place) { place = it }
                Field(stringResource(R.string.client_phone), phone, type = KeyboardType.Phone, hint = stringResource(R.string.client_phone_hint)) { t -> phone = t.filter { it.isDigit() || it in "+ -" }.take(20) }
                Field(stringResource(R.string.note), note, last = true) { note = it }
            }
            Panel {
                Text(stringResource(R.string.works_choose), style = MaterialTheme.typography.titleSmall)
                Several((shop.works + old?.works.orEmpty()).distinct().map { it to word(it) }, works) { works = ArrayList(it) }
            }
            Panel {
                Segments(listOf(false to stringResource(R.string.quotation), true to stringResource(R.string.labour_only)), labour) { labour = it; rent = null }
                val many = works.size > 1
                Segments(listOf(false to stringResource(if (many) R.string.one_price else R.string.fixed_price), true to stringResource(if (many) R.string.price_each else R.string.by_measure)), measured) { measured = it }
                if (measured) Text(stringResource(if (many) R.string.price_each_note else R.string.by_measure_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else MoneyField(stringResource(R.string.agreed_price), price, last = true, hint = stringResource(R.string.agreed_price_hint)) { price = it }
                if (shop.useTools) {
                    Text(stringResource(R.string.rent_on_bill), style = MaterialTheme.typography.titleSmall)
                    Segments(listOf(true to stringResource(R.string.include), false to stringResource(R.string.leave_out)), rent ?: labour) { rent = it }
                }
                if (old != null && Book.canDeleteSite(shop, id)) TextButton({ sure = true }) { Text(stringResource(R.string.delete)) }
            }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), client.isNotBlank() && works.isNotEmpty()) {
            var made = 0L
            app.store.update {
                made = it.nextId
                val next = Book.saveSite(it, (it.site(id) ?: Site(0, "", "")).copy(client = client.trim(), work = works.first(), more = works.drop(1), place = place.trim(), phone = phone.trim(), note = note.trim(), labourOnly = labour, price = Rupee.parse(price) ?: 0, rent = rent ?: labour, measured = measured))
                val before = old?.takeIf { x -> x.measured }?.works.orEmpty()
                if (!measured) next else Office.plan(next, if (id == 0L) made else id, (works - before.toSet()).map { w -> word(ctx, w) }, (before - works.toSet()).map { w -> word(ctx, w) })
            }
            // The prices come next.
            if (old == null && measured) nav.swap("site/$made") else nav.back()
        }
    }
    if (sure) Sure(stringResource(R.string.delete_name, client), null, stringResource(R.string.delete), { sure = false }) { nav.back(); nav.back(); app.store.update { Book.deleteSite(it, id) } }
}

/** Material, transport or another cost of a site, with a photo of its bill if wanted. */
@Composable
fun SpendForm(app: App, shop: Shop, site: Long, id: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    val old = shop.spends.find { it.id == id }
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf(old?.kind ?: SpendKind.MATERIAL) }
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    var quantity by rememberSaveable { mutableStateOf(old?.quantity ?: "") }
    var amount by rememberSaveable { mutableStateOf(old?.let { Rupee.typed(it.amount) } ?: "") }
    var billed by rememberSaveable { mutableStateOf(old?.billed ?: (shop.site(site)?.labourOnly == true)) }
    var date by rememberSaveable { mutableLongStateOf(old?.date ?: today.toEpochDay()) }
    var file by rememberSaveable { mutableStateOf(old?.file ?: "") }
    var busy by remember { mutableStateOf(false) }
    var calendar by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    /** A photo that was picked here but isn't saved with the record must not stay behind. */
    fun drop(name: String) { if (name.isNotEmpty() && name != old?.file) Pictures.delete(ctx, listOf(name)) }
    fun leave() { drop(file); nav.back() }
    val pick = rememberPhotoPick(1) { uris ->
        uris.firstOrNull()?.let { uri -> busy = true; scope.launch { val f = Pictures.add(ctx, uri); if (f == null) Toast.makeText(ctx, ctx.getString(R.string.photos_bad, 1), Toast.LENGTH_LONG).show() else { drop(file); file = f }; busy = false } }
    }
    val paise = Rupee.parse(amount) ?: 0
    BackHandler { leave() }
    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(R.string.add_spend), shop.site(site)?.title(), ::leave)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Segments(SpendKind.entries.map { it to stringResource(it.label) }, kind) { kind = it }
                Field(stringResource(R.string.what), name, hint = stringResource(R.string.what_hint)) { name = it }
                Field(stringResource(R.string.quantity_optional), quantity) { quantity = it }
                MoneyField(stringResource(R.string.amount), amount, last = true) { amount = it }
                Text(stringResource(R.string.client_pays), style = MaterialTheme.typography.titleSmall)
                Segments(listOf(true to stringResource(R.string.include), false to stringResource(R.string.leave_out)), billed) { billed = it }
            }
            CardRow(stringResource(R.string.date), day(date).text(locale(), "EEEE, d MMMM"), { calendar = true }) { Line(Ic.DATE, 22.dp, MaterialTheme.colorScheme.primary) }
            if (file.isNotEmpty()) Picture(file, true, stringResource(R.string.bill_photo), Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 120.dp, max = 420.dp), ContentScale.Fit)
            Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp)) {
                SoftButton(stringResource(if (file.isEmpty()) R.string.add_bill_photo else R.string.other_photo), Modifier.weight(1f), !busy, pick)
                if (file.isNotEmpty()) SoftButton(stringResource(R.string.remove), Modifier.weight(1f), !busy) { drop(file); file = "" }
            }
            if (old != null) TextButton({ sure = true }, Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.delete)) }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), paise > 0 && !busy) {
            app.store.update { Office.addSpend(it, Spend(id, site, kind, date, name.trim(), quantity.trim(), paise, billed, file)) }
            if (old != null && old.file.isNotEmpty() && old.file != file) Pictures.delete(ctx, listOf(old.file))
            nav.back()
        }
    }
    if (calendar) PickDate(day(date), today, { calendar = false }) { date = it.toEpochDay() }
    if (sure && old != null) Sure(stringResource(R.string.delete_name, Rupee.text(old.amount)), null, stringResource(R.string.delete), { sure = false }) {
        leave(); app.store.update { Office.removeSpend(it, id) }; if (old.file.isNotEmpty()) Pictures.delete(ctx, listOf(old.file))
    }
}

@Composable
fun ReceiptForm(app: App, shop: Shop, site: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var calendar by remember { mutableStateOf(false) }
    val paise = Rupee.parse(amount) ?: 0
    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(R.string.client_payment), shop.site(site)?.title(), nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel { MoneyField(stringResource(R.string.amount), amount) { amount = it }; Field(stringResource(R.string.note), note, last = true) { note = it } }
            CardRow(stringResource(R.string.date), day(date).text(locale(), "EEEE, d MMMM"), { calendar = true }) { Line(Ic.DATE, 22.dp, MaterialTheme.colorScheme.primary) }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), paise > 0) { app.store.update { Office.addReceipt(it, Receipt(0, site, date, paise, note.trim())) }; nav.back() }
    }
    if (calendar) PickDate(day(date), today, { calendar = false }) { date = it.toEpochDay() }
}
