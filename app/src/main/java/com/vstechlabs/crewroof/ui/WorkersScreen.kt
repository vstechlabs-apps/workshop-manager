package com.vstechlabs.crewroof.ui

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.logic.Book
import com.vstechlabs.crewroof.logic.MoneyKind
import com.vstechlabs.crewroof.logic.Pay
import com.vstechlabs.crewroof.logic.Rupee
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Span
import com.vstechlabs.crewroof.logic.Week
import com.vstechlabs.crewroof.logic.Worker
import java.time.LocalDate
import java.time.YearMonth

/** The top of a main screen: its name and what can be added. */
@Composable
fun TabTitle(title: String, add: String, onBack: (() -> Unit)? = null, onAdd: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = if (onBack == null) 20.dp else 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    if (onBack != null) RoundButton(Ic.BACK, stringResource(R.string.back), onClick = onBack)
    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
    RoundButton(Ic.PLUS, add, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary, onClick = onAdd)
}

@Composable
fun WorkersScreen(shop: Shop, modifier: Modifier, nav: Nav) = Column(modifier) {
    TabTitle(stringResource(R.string.workers), stringResource(R.string.add_worker), nav::back) { nav.editWorker() }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        if (shop.workers.isEmpty()) Empty(stringResource(R.string.no_workers))
        val (here, left) = shop.workers.partition { it.active }
        here.forEach { WorkerRow(it, nav) }
        if (left.isNotEmpty()) { SectionLabel(stringResource(R.string.left_shop)); left.forEach { WorkerRow(it, nav) } }
    }
}

@Composable
private fun WorkerRow(w: Worker, nav: Nav) = CardRow(w.name, word(w.role), { nav.worker(w.id) }) {
    Column(horizontalAlignment = Alignment.End) {
        Text(Rupee.text(w.wage), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.ot) + " " + Rupee.text(w.ot), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** How a worker stands now, and each month's figures. */
@Composable
fun WorkerScreen(shop: Shop, id: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    val w = shop.worker(id) ?: return
    var back by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.from(today).minusMonths(back.toLong())
    val t = remember(shop, id, month) { Pay.month(shop, id, month) }
    val now = remember(shop, id) { Pay.balance(shop, id) }
    Column(modifier) {
        ScreenTitle(w.name, word(w.role), nav::back) { RoundButton(Ic.EDIT, stringResource(R.string.edit)) { nav.editWorker(id) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Hero {
                Mover(month.text(locale()), null, { back++ }, if (back > 0) ({ back-- }) else null)
                Row {
                    Figure(count(t.dayCount), stringResource(R.string.days), Modifier.weight(1f))
                    Figure("${Span.hours(t.otMinutes)} h", stringResource(R.string.overtime), Modifier.weight(1f))
                    Figure("${t.absent}", stringResource(R.string.absent), Modifier.weight(1f))
                }
                Row {
                    Figure(Rupee.text(t.earned), stringResource(R.string.earned), Modifier.weight(1f), strong = true)
                    Figure(Rupee.text(t.advances), stringResource(R.string.advances), Modifier.weight(1f))
                }
            }
            Panel {
                Pair2(stringResource(if (now < 0) R.string.owes_now else R.string.earned_now), Rupee.text(Math.abs(now)), strong = true, color = if (now < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                Pair2(stringResource(R.string.day_wage), Rupee.text(w.wage)); Pair2(stringResource(R.string.ot_hour), Rupee.text(w.ot))
            }
            Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp)) {
                SoftButton(stringResource(R.string.payslip), Modifier.weight(1f)) { nav.slip(id, Week.of(today, shop.payDay)) }
                SoftButton(stringResource(R.string.give_advance), Modifier.weight(1f)) { nav.money(MoneyKind.ADVANCE, id) }
            }
        }
    }
}

@Composable
fun WorkerForm(app: App, shop: Shop, id: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    val old = shop.worker(id)
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    var role by rememberSaveable { mutableStateOf(old?.role ?: shop.roles.first()) }
    var wage by rememberSaveable { mutableStateOf(old?.let { Rupee.typed(it.wage) } ?: "") }
    var ot by rememberSaveable { mutableStateOf(old?.let { Rupee.typed(it.ot) } ?: "") }
    var active by rememberSaveable { mutableStateOf(old?.active ?: true) }
    var week by rememberSaveable { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val w = Worker(id, name.trim(), role, Rupee.parse(wage) ?: -1, if (ot.isEmpty()) 0 else Rupee.parse(ot) ?: -1, active)
    val start = Week.of(today, shop.payDay).dates.first
    /** Days of this week that are already counted at the old rates. */
    val counted = old != null && (old.wage != w.wage || old.ot != w.ot) && shop.days.any { it.worker == id && it.date >= start }

    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(if (old == null) R.string.add_worker else R.string.edit), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Field(stringResource(R.string.name), name) { name = it }
                Text(stringResource(R.string.job), style = MaterialTheme.typography.titleSmall)
                Choices(Book.choices(shop.roles, old?.role).map { it to word(it) }, role) { role = it }
            }
            Panel {
                MoneyField(stringResource(R.string.day_wage), wage, hint = stringResource(R.string.for_hours, Span.hours(shop.full))) { wage = it }
                MoneyField(stringResource(R.string.ot_hour), ot, last = true) { ot = it }
                if (counted) {
                    Text(stringResource(R.string.new_rate_from), style = MaterialTheme.typography.titleSmall)
                    Segments(listOf(false to stringResource(R.string.from_next_mark), true to stringResource(R.string.this_week_too)), week) { week = it }
                }
            }
            if (old != null) Panel {
                Text(stringResource(R.string.works_here), style = MaterialTheme.typography.titleSmall)
                Segments(listOf(true to stringResource(R.string.yes), false to stringResource(R.string.left_shop)), active) { active = it }
                if (Book.canDeleteWorker(shop, id)) TextButton({ sure = true }) { Text(stringResource(R.string.delete)) }
            }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), w.name.isNotEmpty() && w.wage > 0 && w.ot >= 0) {
            app.store.update { Book.saveWorker(it, w, System.currentTimeMillis(), today.toEpochDay(), if (counted && week) start else null) }
            nav.back()
        }
    }
    if (sure) Sure(stringResource(R.string.delete_name, name), null, stringResource(R.string.delete), { sure = false }) { nav.back(); nav.back(); app.store.update { Book.deleteWorker(it, id) } }
}
