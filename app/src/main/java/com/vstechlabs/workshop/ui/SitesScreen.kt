package com.vstechlabs.workshop.ui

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vstechlabs.workshop.App
import com.vstechlabs.workshop.R
import com.vstechlabs.workshop.logic.Book
import com.vstechlabs.workshop.logic.Pay
import com.vstechlabs.workshop.logic.Rupee
import com.vstechlabs.workshop.logic.Shop
import com.vstechlabs.workshop.logic.Site
import com.vstechlabs.workshop.logic.Span
import com.vstechlabs.workshop.logic.Work
import kotlin.math.roundToInt

fun count(days: Double): String = ((days * 100).roundToInt() / 100.0).toString().removeSuffix(".0")

@Composable
fun SitesScreen(shop: Shop, modifier: Modifier, nav: Nav) {
    var done by rememberSaveable { mutableStateOf(false) }
    val costs = remember(shop.days, shop.sites) { shop.sites.associate { s -> s.id to Pay.labour(shop, s.id).sumOf { it.cost } } }
    Column(modifier) {
        TabTitle(stringResource(R.string.sites), stringResource(R.string.add_site)) { nav.editSite() }
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            Segments(listOf(false to stringResource(R.string.running), true to stringResource(R.string.finished)), done) { done = it }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            val list = shop.sites.filter { it.done == done }.sortedByDescending { it.id }
            if (list.isEmpty()) Empty(stringResource(if (done) R.string.no_finished else R.string.no_sites))
            list.forEach { s ->
                CardRow(s.title(), listOf(s.place, stringResource(R.string.labour) + " " + Rupee.text(costs[s.id] ?: 0)).filter { it.isNotEmpty() }.joinToString(" · "), { nav.site(s.id) }) {
                    Tag(stringResource(if (s.labourOnly) R.string.labour_only else R.string.quotation))
                }
            }
        }
    }
}

/** Who worked at a site, for how long, and what that cost. */
@Composable
fun SiteScreen(app: App, shop: Shop, id: Long, modifier: Modifier, nav: Nav) {
    val s = shop.site(id) ?: return
    val labour = remember(shop.days, id) { Pay.labour(shop, id) }
    Column(modifier) {
        ScreenTitle(s.title(), s.place.ifEmpty { null }, nav::back) { RoundButton(Ic.EDIT, stringResource(R.string.edit)) { nav.editSite(id) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Hero {
                Figure(Rupee.text(labour.sumOf { it.cost }), stringResource(R.string.labour_so_far), Modifier, strong = true)
                Row {
                    Figure(count(labour.sumOf { it.dayCount }), stringResource(R.string.worker_days), Modifier.weight(1f))
                    Figure("${Span.hours(labour.sumOf { it.otMinutes })} h", stringResource(R.string.overtime), Modifier.weight(1f))
                }
            }
            Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                Tag(stringResource(if (s.labourOnly) R.string.labour_only else R.string.quotation))
                if (s.done) Tag(stringResource(R.string.finished))
            }
            if (s.note.isNotEmpty()) Panel { Text(s.note) }
            if (labour.isEmpty()) Empty(stringResource(R.string.nobody_yet))
            Column {
                labour.forEach { x ->
                    CardRow(shop.worker(x.worker)?.name.orEmpty(), stringResource(R.string.days_n, count(x.dayCount)) + if (x.otMinutes > 0) " · ${Span.hours(x.otMinutes)} h " + stringResource(R.string.ot) else "") {
                        Text(Rupee.text(x.cost), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        SoftButton(stringResource(if (s.done) R.string.open_again else R.string.finish_site), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            app.store.update { Book.saveSite(it, s.copy(done = !s.done)) }
        }
    }
}

@Composable
fun SiteForm(app: App, shop: Shop, id: Long, modifier: Modifier, nav: Nav) {
    val old = shop.site(id)
    var client by rememberSaveable { mutableStateOf(old?.client ?: "") }
    var place by rememberSaveable { mutableStateOf(old?.place ?: "") }
    var note by rememberSaveable { mutableStateOf(old?.note ?: "") }
    var work by rememberSaveable { mutableStateOf(old?.work ?: Work.GATE) }
    var labour by rememberSaveable { mutableStateOf(old?.labourOnly ?: false) }
    var sure by remember { mutableStateOf(false) }
    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(if (old == null) R.string.add_site else R.string.edit), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Field(stringResource(R.string.client), client) { client = it }
                Field(stringResource(R.string.place), place) { place = it }
                Field(stringResource(R.string.note), note, last = true) { note = it }
            }
            Panel {
                Text(stringResource(R.string.work), style = MaterialTheme.typography.titleSmall)
                Choices(Work.entries.map { it to stringResource(it.label) }, work) { work = it }
            }
            Panel {
                Segments(listOf(false to stringResource(R.string.quotation), true to stringResource(R.string.labour_only)), labour) { labour = it }
                if (old != null && Book.canDeleteSite(shop, id)) TextButton({ sure = true }) { Text(stringResource(R.string.delete)) }
            }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), client.isNotBlank()) {
            app.store.update { Book.saveSite(it, Site(id, client.trim(), work, place.trim(), note.trim(), labour, old?.done ?: false)) }
            nav.back()
        }
    }
    if (sure) Sure(stringResource(R.string.delete_name, client), null, stringResource(R.string.delete), { sure = false }) { nav.back(); nav.back(); app.store.update { Book.deleteSite(it, id) } }
}
