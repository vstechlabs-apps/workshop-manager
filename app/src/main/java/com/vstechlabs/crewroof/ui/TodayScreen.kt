package com.vstechlabs.crewroof.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.logic.Book
import com.vstechlabs.crewroof.logic.Day
import com.vstechlabs.crewroof.logic.MoneyKind
import com.vstechlabs.crewroof.logic.Pay
import com.vstechlabs.crewroof.logic.Rupee
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Span
import com.vstechlabs.crewroof.logic.Week
import java.time.LocalDate

private const val REMIND = 7 * 86_400_000L

/** Who works where on one day. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(app: App, shop: Shop, date: LocalDate, today: LocalDate, modifier: Modifier, onDate: (LocalDate) -> Unit, nav: Nav) {
    val epoch = date.toEpochDay()
    val l = locale()
    val now = System.currentTimeMillis()
    val marked = remember(shop.days, epoch) { shop.days.filter { it.date == epoch } }
    val open = shop.activeWorkers.filter { w -> marked.none { it.worker == w.id } }
    var chosen by remember(epoch) { mutableStateOf(emptySet<Long>()) }
    /** Null = one tap on a place sends them there for the whole day. */
    var places by remember(epoch) { mutableStateOf<List<Long>?>(null) }
    var calendar by remember { mutableStateOf(false) }
    val due = remember(shop, today) { Pay.slips(shop, Week.of(today, shop.payDay)).sumOf { it.due } }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(shop.name.ifEmpty { stringResource(R.string.app_name) }, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RoundButton(Ic.SETTINGS, stringResource(R.string.settings), onClick = nav::settings)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Hero {
                Mover(
                    if (date == today) stringResource(R.string.today) else date.text(l, "EEEE"), date.text(l, "EEE, d MMM yyyy"),
                    { onDate(date.minusDays(1)) }, if (date < today) ({ onDate(date.plusDays(1)) }) else null, { calendar = true },
                )
                Row {
                    Figure("${marked.count { !it.absent }}", stringResource(R.string.present), Modifier.weight(1f))
                    Figure("${marked.count { it.absent }}", stringResource(R.string.absent), Modifier.weight(1f))
                    Figure("${Span.hours(marked.sumOf { it.otMinutes })} h", stringResource(R.string.overtime), Modifier.weight(1f))
                }
                if (due > 0) Pair2Hero(stringResource(R.string.left_this_week), Rupee.text(due))
            }
            Notices(app, shop, now, nav)

            if (open.isNotEmpty()) Panel {
                Text(stringResource(R.string.not_marked, open.size), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    open.forEach { w -> Pill(w.name, w.id in chosen) { chosen = if (w.id in chosen) chosen - w.id else chosen + w.id } }
                    if (open.size > 1 && chosen.size < open.size) TextButton({ chosen = open.map { it.id }.toSet() }) { Text(stringResource(R.string.all)) }
                }
                if (chosen.isEmpty()) {
                    Text(rich(R.string.mark_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Book.lastWorkDay(shop, epoch)?.let { last ->
                        SoftButton(stringResource(R.string.same_as, day(last).text(l)), Modifier.fillMaxWidth()) { app.store.update { Book.copyLast(it, epoch, now) } }
                    }
                } else {
                    fun send(site: Long?) { app.store.update { Book.assign(it, chosen, epoch, site, now) }; chosen = emptySet() }
                    Text(stringResource(R.string.where), style = MaterialTheme.typography.titleSmall)
                    val off = MaterialTheme.colorScheme.tertiary
                    val picked = places
                    val running = shop.sites.filter { !it.done }
                    if (picked != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            (listOf(Shop.WORKSHOP) + running.map { it.id }).forEach { x -> Pill(shop.siteName(x), x in picked) { places = if (x in picked) picked - x else picked + x } }
                        }
                        Text(stringResource(R.string.several_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SoftButton(stringResource(R.string.cancel), Modifier.weight(0.4f)) { places = null }
                            MainButton(stringResource(R.string.put_at, picked.size), Modifier.weight(0.6f), picked.size > 1) { app.store.update { Book.assignShared(it, chosen, epoch, picked, now) }; chosen = emptySet(); places = null }
                        }
                    } else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlacePill(stringResource(R.string.workshop), off) { send(Shop.WORKSHOP) }
                        running.forEach { s -> PlacePill(s.title(), off) { send(s.id) } }
                        if (running.isNotEmpty()) Pill(stringResource(R.string.several_places), false) { places = emptyList() }
                        PlacePill(stringResource(R.string.absent), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer) { send(null) }
                    }
                }
            }

            marked.flatMap { d -> d.parts.map { it.site } }.distinct().sortedBy { if (it == Shop.WORKSHOP) Long.MAX_VALUE else it }.forEach { place ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(shop.siteName(place), style = MaterialTheme.typography.titleMedium)
                            shop.site(place)?.place?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        shop.site(place)?.let { Tag(stringResource(if (it.labourOnly) R.string.labour_only else R.string.quotation)) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        marked.forEach { d -> d.parts.filter { it.site == place }.forEach { p -> Pill(chip(shop, d, p.minutes, p.ot), false) { nav.day(d.worker, epoch) } } }
                    }
                }
            }
            marked.filter { it.absent }.takeIf { it.isNotEmpty() }?.let { gone ->
                Panel {
                    Text(stringResource(R.string.absent), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        gone.forEach { d -> Pill(shop.worker(d.worker)?.name.orEmpty(), false, off = MaterialTheme.colorScheme.errorContainer) { nav.day(d.worker, epoch) } }
                    }
                }
            }
            if (marked.isNotEmpty()) Text(stringResource(R.string.tap_to_change), Modifier.padding(horizontal = 24.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (shop.activeWorkers.isNotEmpty()) MainButton(stringResource(R.string.give_advance), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { nav.money(MoneyKind.ADVANCE) }
    }
    if (calendar) PickDate(date, today, { calendar = false }, onDate)
}

@Composable
private fun Pair2Hero(name: String, value: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.inversePrimary)
}

@Composable
private fun PlacePill(label: String, back: androidx.compose.ui.graphics.Color, front: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onTertiary, onClick: () -> Unit) =
    androidx.compose.material3.Button(onClick, colors = androidx.compose.material3.ButtonDefaults.buttonColors(back, front)) { Text(label, style = MaterialTheme.typography.labelLarge) }

/** The name, and the hours only when they aren't the usual ones. */
@Composable
private fun chip(shop: Shop, d: Day, minutes: Int, ot: Int): String =
    shop.worker(d.worker)?.name.orEmpty() + (if (minutes != d.full) " · ${Span.hours(minutes)} h" else "") + (if (ot > 0) " · +${Span.hours(ot)} h " + stringResource(R.string.ot) else "")

/** What to do first, and what could cost the shop its records. */
@Composable
private fun Notices(app: App, shop: Shop, now: Long, nav: Nav) {
    val failed by app.store.failed.collectAsStateWithLifecycle()
    val settings by app.prefs.settings.collectAsStateWithLifecycle()
    if (failed) Warning(stringResource(R.string.not_saved), stringResource(R.string.try_again)) { app.store.retry() }
    if (settings.autoFailed) Warning(stringResource(R.string.auto_failed), stringResource(R.string.settings), nav::settings)
    if (app.store.damaged && shop.workers.isEmpty()) Warning(stringResource(R.string.damaged), stringResource(R.string.settings), nav::settings)
    if (shop.workers.isEmpty()) Column {
        SectionLabel(stringResource(R.string.start_here))
        if (shop.trade == null) CardRow(stringResource(R.string.the_shop), stringResource(R.string.business_note), nav::shop) { Line(Ic.PLUS, 20.dp, MaterialTheme.colorScheme.primary) }
        CardRow(stringResource(R.string.add_worker), stringResource(R.string.add_worker_note), { nav.editWorker() }) { Line(Ic.PLUS, 20.dp, MaterialTheme.colorScheme.primary) }
        if (shop.sites.isEmpty()) CardRow(stringResource(R.string.add_site), stringResource(R.string.add_site_note), { nav.editSite() }) { Line(Ic.PLUS, 20.dp, MaterialTheme.colorScheme.primary) }
    }
    if (shop.days.size >= 10 && now - settings.backup > REMIND) Column {
        CardRow(stringResource(R.string.backup_due), stringResource(R.string.backup_due_note), nav::settings) { Line(Ic.NEXT, 20.dp, MaterialTheme.colorScheme.primary) }
    }
}

