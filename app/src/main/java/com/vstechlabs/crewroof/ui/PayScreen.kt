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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.vstechlabs.crewroof.logic.Slip
import com.vstechlabs.crewroof.logic.Span
import com.vstechlabs.crewroof.logic.Week
import java.time.LocalDate

@Composable
fun weekText(w: Week): String {
    val l = locale()
    return w.start.text(l, if (w.start.month == w.end.month) "d" else "d MMM") + "–" + w.end.text(l, "d MMM")
}

/** What everyone gets for one week. */
@Composable
fun PayScreen(app: App, shop: Shop, week: Week, today: LocalDate, modifier: Modifier, onWeek: (Week) -> Unit, nav: Nav) {
    val slips = remember(shop, week) { Pay.slips(shop, week) }
    val due = slips.filter { it.due > 0 }
    var sure by remember { mutableStateOf(false) }
    Column(modifier) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Hero {
                Mover(weekText(week), stringResource(R.string.pay_day_is, week.end.text(locale())), { onWeek(week.before()) }, if (week.end < today) ({ onWeek(week.next()) }) else null)
                Figure(Rupee.text(due.sumOf { it.due }), stringResource(R.string.left_to_pay), Modifier, strong = true)
                Row {
                    Figure(Rupee.text(slips.sumOf { it.paid }), stringResource(R.string.paid), Modifier.weight(1f))
                    Figure(Rupee.text(slips.sumOf { it.sum(MoneyKind.ADVANCE) }), stringResource(R.string.advances), Modifier.weight(1f))
                }
            }
            if (slips.isEmpty()) Empty(stringResource(R.string.no_workers))
            Column { slips.forEach { s -> SlipRow(s) { nav.slip(s.worker.id, week) } } }
        }
        if (due.isNotEmpty()) MainButton(stringResource(R.string.mark_paid, due.size), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { sure = true }
    }
    if (sure) Sure(
        stringResource(R.string.mark_paid_sure, Rupee.text(due.sumOf { it.due })),
        due.joinToString("\n") { "${it.worker.name}: ${Rupee.text(it.due)}" } + if (today < week.end) "\n\n" + stringResource(R.string.week_not_over) else "",
        stringResource(R.string.yes_paid), { sure = false },
    ) { app.store.update { Book.payAll(it, due.map { s -> s.worker.id }, week, today.toEpochDay()) } }
}

/** How the amount came about, in one line. */
@Composable
fun slipLine(s: Slip): String = listOfNotNull(
    s.work.sumOf { it.minutes }.takeIf { it > 0 }?.let { s.work.map { r -> stringResource(R.string.days_n, Span.days(r.minutes, r.full)) + " × " + Rupee.plain(r.rate) }.joinToString(" + ") },
    s.overtime.sumOf { it.minutes }.takeIf { it > 0 }?.let { "${Span.hours(it)} h " + stringResource(R.string.ot) },
    s.sum(MoneyKind.ADVANCE).takeIf { it > 0 }?.let { "−${Rupee.plain(it)} " + stringResource(R.string.advance_short) },
    s.opening.takeIf { it != 0L }?.let { stringResource(R.string.from_before, (if (it < 0) "−" else "+") + Rupee.plain(it)) },
).joinToString(" · ").ifEmpty { stringResource(R.string.no_work) }

@Composable
private fun SlipRow(s: Slip, onClick: () -> Unit) = CardRow(s.worker.name, slipLine(s), onClick) {
    Column(horizontalAlignment = Alignment.End) {
        val good = StatusColours(true).second
        Text(Rupee.text(if (s.due > 0) s.due else if (s.paid > 0) s.paid else s.closing.coerceAtMost(0)), style = MaterialTheme.typography.titleMedium, color = if (s.closing < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        when {
            s.due > 0 && s.paid > 0 -> Text(stringResource(R.string.part_paid), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            s.due > 0 -> Text(stringResource(R.string.payslip), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            s.paid > 0 -> Row(Modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Line(Ic.TICK, 14.dp, good, width = 3f); Text(stringResource(R.string.paid), color = good, style = MaterialTheme.typography.labelMedium) }
            s.closing < 0 -> Text(stringResource(R.string.to_cut), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
            s.closing > 0 -> Text(stringResource(R.string.paid_later), color = good, style = MaterialTheme.typography.labelMedium)
        }
    }
}
