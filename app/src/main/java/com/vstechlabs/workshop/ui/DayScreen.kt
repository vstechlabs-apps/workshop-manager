package com.vstechlabs.workshop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vstechlabs.workshop.App
import com.vstechlabs.workshop.R
import com.vstechlabs.workshop.logic.Book
import com.vstechlabs.workshop.logic.Day
import com.vstechlabs.workshop.logic.DayEdit
import com.vstechlabs.workshop.logic.Pay
import com.vstechlabs.workshop.logic.Rupee
import com.vstechlabs.workshop.logic.Shop
import com.vstechlabs.workshop.logic.Span

/** One worker's day: whole, half or absent, where, overtime, and another wage for this day only. Every tap is saved at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayScreen(app: App, shop: Shop, worker: Long, date: Long, modifier: Modifier, nav: Nav) {
    val w = shop.worker(worker) ?: return
    val saved = shop.day(worker, date)
    val d = saved ?: Book.newDay(shop, worker, date, emptyList())!!
    /** Where he most likely was: the place of the last day he worked. */
    val home = shop.days.filter { it.worker == worker && !it.absent && it.date < date }.maxByOrNull { it.date }?.parts?.firstOrNull()?.site?.takeIf { Book.open(shop, it) } ?: Shop.WORKSHOP
    fun set(change: (Day) -> Day) = app.store.update { s -> (s.day(worker, date) ?: Book.newDay(s, worker, date, emptyList()))?.let { Book.setDay(s, change(it), System.currentTimeMillis()) } ?: s }
    var wage by rememberSaveable { mutableStateOf(Rupee.typed(d.wage)) }
    var ot by rememberSaveable { mutableStateOf(Rupee.typed(d.ot)) }

    Column(modifier.imePadding()) {
        ScreenTitle(w.name, day(date).text(locale(), "EEEE, d MMMM"), nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                val now = when { saved == null -> ""; d.absent -> "A"; d.minutes == d.full -> "F"; d.minutes * 2 == d.full -> "H"; else -> "" }
                Segments(listOf("F" to stringResource(R.string.full_day), "H" to stringResource(R.string.half_day), "A" to stringResource(R.string.absent)), now) { v ->
                    set { if (v == "A") DayEdit.absent(it) else DayEdit.whole(it, home, half = v == "H") }
                }
            }
            d.parts.forEachIndexed { i, p ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.where), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        if (d.parts.size > 1) RoundButton(Ic.BIN, stringResource(R.string.remove)) { set { DayEdit.remove(it, i) } }
                    }
                    val used = d.parts.map { it.site } - p.site
                    val places = listOf(Shop.WORKSHOP) + shop.sites.filter { !it.done || it.id == p.site }.map { it.id }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (places - used.toSet()).forEach { s -> Pill(shop.siteName(s), s == p.site) { set { DayEdit.place(it, i, s) } } }
                    }
                    val h = stringResource(R.string.hours)
                    Stepper(h, "${Span.hours(p.minutes)} h", { set { DayEdit.hours(it, i, -DayEdit.STEP) } }) { set { DayEdit.hours(it, i, DayEdit.STEP) } }
                    Stepper(stringResource(R.string.overtime), "${Span.hours(p.ot)} h", { set { DayEdit.overtime(it, i, -DayEdit.STEP) } }) { set { DayEdit.overtime(it, i, DayEdit.STEP) } }
                }
            }
            val free = listOf(Shop.WORKSHOP) + shop.sites.filter { !it.done }.map { it.id } - d.parts.map { it.site }.toSet()
            free.firstOrNull { x -> d.parts.none { it.site == x } }?.takeIf { !d.absent }?.let { next ->
                SoftButton(stringResource(R.string.another_place), Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { set { DayEdit.split(it, next) } }
            }
            if (!d.absent) Panel {
                Text(stringResource(R.string.this_day_only), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyField(stringResource(R.string.day_wage), wage, Modifier.weight(1f)) { t -> wage = t; Rupee.parse(t)?.let { v -> set { it.copy(wage = v) } } }
                    MoneyField(stringResource(R.string.ot_hour), ot, Modifier.weight(1f), last = true) { t -> ot = t; Rupee.parse(t)?.let { v -> set { it.copy(ot = v) } } }
                }
                Pair2(stringResource(R.string.earned), Rupee.text(Pay.of(d)), strong = true)
            }
            if (saved != null) TextButton({ app.store.update { Book.clearDay(it, worker, date, System.currentTimeMillis()) }; nav.back() }, Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.clear_mark)) }
        }
        MainButton(stringResource(R.string.done), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), onClick = nav::back)
    }
}
