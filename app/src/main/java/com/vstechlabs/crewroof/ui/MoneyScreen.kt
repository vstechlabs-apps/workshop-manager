package com.vstechlabs.crewroof.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import java.time.LocalDate

/** Cash advance, bonus, cut, or a payment of another amount than what is due. */
@Composable
fun MoneyScreen(app: App, shop: Shop, kind: MoneyKind, worker: Long, forDay: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    var who by rememberSaveable { mutableLongStateOf(worker) }
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    /** A past week's advance starts on that week's last day, and the payment itself always today. */
    var date by rememberSaveable { mutableLongStateOf(if (kind == MoneyKind.PAID || forDay == 0L) today.toEpochDay() else minOf(forDay, today.toEpochDay())) }
    var calendar by remember { mutableStateOf(false) }
    val paise = Rupee.parse(amount) ?: 0
    val now = if (who == 0L) 0L else remember(shop, who) { Pay.balance(shop, who) }

    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(if (kind == MoneyKind.PAID) R.string.other_amount else kind.label), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Text(stringResource(R.string.who), style = MaterialTheme.typography.titleSmall)
                Choices((if (worker == 0L) shop.activeWorkers else shop.workers.filter { it.id == worker }).map { it.id to it.name }, who) { who = it }
                if (who != 0L) Pair2(stringResource(if (now < 0) R.string.owes_now else R.string.earned_now), Rupee.text(Math.abs(now)))
            }
            Panel {
                MoneyField(stringResource(R.string.amount), amount) { amount = it }
                Field(stringResource(R.string.note), note, last = true) { note = it }
                if (kind == MoneyKind.ADVANCE && who != 0L && paise > now) Text(stringResource(R.string.more_than_earned), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            CardRow(stringResource(R.string.date), day(date).text(locale(), "EEEE, d MMMM"), { calendar = true }) { Line(Ic.DATE, 22.dp, MaterialTheme.colorScheme.primary) }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), who != 0L && paise > 0) {
            app.store.update { Book.addMoney(it, who, kind, date, if (kind == MoneyKind.PAID) forDay else date, paise, note) }
            nav.back()
        }
    }
    if (calendar) PickDate(day(date), today, { calendar = false }) { date = it.toEpochDay() }
}
