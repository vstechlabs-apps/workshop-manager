package com.vstechlabs.crewroof.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.logic.Office
import com.vstechlabs.crewroof.logic.Rupee
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Site
import com.vstechlabs.crewroof.logic.Week
import java.time.LocalDate
import java.time.YearMonth

/** The whole business for a month or a week. */
@Composable
fun SummaryScreen(shop: Shop, today: LocalDate, modifier: Modifier, nav: Nav) {
    var weekly by rememberSaveable { mutableStateOf(false) }
    var back by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.from(today).minusMonths(back.toLong()); val week = Week.of(today.minusWeeks(back.toLong()), shop.payDay)
    val days = if (weekly) week.dates else month.atDay(1).toEpochDay()..month.atEndOfMonth().toEpochDay()
    val now = today.toEpochDay()
    val x = remember(shop, days, now) { Office.period(shop, days, now) }
    val done = remember(shop, days, now) { Office.finished(shop, days, now) }
    Column(modifier) {
        ScreenTitle(stringResource(R.string.summary), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) { Segments(listOf(false to stringResource(R.string.month), true to stringResource(R.string.week)), weekly) { weekly = it; back = 0 } }
            Hero {
                Mover(if (weekly) weekText(week) else month.text(locale()), null, { back++ }, if (back > 0) ({ back-- }) else null)
                Figure(Rupee.text(x.left), stringResource(if (x.left < 0) R.string.more_out else R.string.more_in), Modifier, strong = true)
                Row { Figure(Rupee.text(x.received), stringResource(R.string.from_clients), Modifier.weight(1f)); Figure(Rupee.text(x.spent), stringResource(R.string.spent), Modifier.weight(1f)) }
            }
            Panel {
                Text(stringResource(R.string.costs), style = MaterialTheme.typography.titleMedium)
                Pair2(stringResource(R.string.wages_earned), Rupee.text(x.labour)); Pair2(stringResource(R.string.materials), Rupee.text(x.materials)); Pair2(stringResource(R.string.transport), Rupee.text(x.transport))
                if (x.other > 0) Pair2(stringResource(R.string.other), Rupee.text(x.other))
                if (x.hire > 0) Pair2(stringResource(R.string.hire_cost), Rupee.text(x.hire))
            }
            Panel {
                Pair2(stringResource(R.string.cash_to_workers), Rupee.text(x.cash))
                if (shop.usePapers) Pair2(stringResource(R.string.bills_made), Rupee.text(x.billed))
            }
            if (done.isNotEmpty()) Column {
                SectionLabel(stringResource(R.string.jobs_finished))
                done.forEach { (s, profit) -> CardRow(s.title(), stringResource(if (profit < 0) R.string.loss else R.string.profit), { nav.site(s.id) }) { Text(Rupee.text(profit), style = MaterialTheme.typography.titleSmall, color = if (profit < 0) MaterialTheme.colorScheme.error else StatusColours(true).second) } }
            }
            Text(stringResource(R.string.summary_how), Modifier.padding(horizontal = 24.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The message to a client who still owes something, in the language of the bills. */
@Composable
fun reminder(app: App, shop: Shop, s: Site, amount: Long): String {
    val settings by app.prefs.settings.collectAsStateWithLifecycle()
    val ctx = SlipText.inLanguage(LocalContext.current, settings.paperLanguage)
    return listOf(
        ctx.getString(R.string.reminder, s.client, word(ctx, s.work), Rupee.text(amount)), if (shop.payTo.isEmpty()) "" else ctx.getString(R.string.pay_to_line, shop.payTo),
        listOf(shop.name, shop.phone).filter { it.isNotEmpty() }.joinToString(", "),
    ).filter { it.isNotEmpty() }.joinToString("\n")
}

/** Which clients still have to pay. */
@Composable
fun DuesScreen(app: App, shop: Shop, today: LocalDate, modifier: Modifier, nav: Nav) {
    val ctx = LocalContext.current
    val (ready, later) = remember(shop, today) { Office.dues(shop, today.toEpochDay()).partition { Office.collectable(shop, it.first) } }
    Column(modifier) {
        ScreenTitle(stringResource(R.string.dues), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp)) {
            if (ready.isEmpty() && later.isEmpty()) Empty(stringResource(R.string.no_dues))
            else Hero { Figure(Rupee.text(ready.sumOf { it.second }), stringResource(R.string.to_collect), Modifier, strong = true); if (later.isNotEmpty()) Figure(Rupee.text(later.sumOf { it.second }), stringResource(R.string.still_running), Modifier) }
            for ((title, list) in listOf(R.string.to_collect to ready, R.string.still_running to later)) if (list.isNotEmpty()) {
                SectionLabel(stringResource(title))
                list.forEach { (s, amount) ->
                    val text = reminder(app, shop, s, amount)
                    CardRow(s.title(), s.place.ifEmpty { null }, { nav.site(s.id) }) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Rupee.text(amount), style = MaterialTheme.typography.titleSmall)
                            TextButton({ Links.message(ctx, s.phone, text) }) { Text(stringResource(R.string.remind)) }
                        }
                    }
                }
            }
        }
    }
}
