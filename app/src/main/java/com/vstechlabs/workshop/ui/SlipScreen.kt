package com.vstechlabs.workshop.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vstechlabs.workshop.App
import com.vstechlabs.workshop.R
import com.vstechlabs.workshop.data.Pictures
import com.vstechlabs.workshop.logic.Book
import com.vstechlabs.workshop.logic.Money
import com.vstechlabs.workshop.logic.MoneyKind
import com.vstechlabs.workshop.logic.Pay
import com.vstechlabs.workshop.logic.Rupee
import com.vstechlabs.workshop.logic.Shop
import com.vstechlabs.workshop.logic.Span
import com.vstechlabs.workshop.logic.Week
import java.time.LocalDate
import kotlinx.coroutines.launch

/** One worker's week: the payslip as he gets it, and below it everything that can be put right. */
@Composable
fun SlipScreen(app: App, shop: Shop, worker: Long, week: Week, today: LocalDate, modifier: Modifier, nav: Nav) {
    val w = shop.worker(worker) ?: return
    val ctx = LocalContext.current; val l = locale(); val scope = rememberCoroutineScope()
    val settings by app.prefs.settings.collectAsStateWithLifecycle()
    val slip = remember(shop, w, week) { Pay.slip(shop, w, week) }
    val text = remember(slip, settings.slipLanguage, l) { SlipText.of(SlipText.inLanguage(ctx, settings.slipLanguage.ifEmpty { l.language }), shop, slip) }
    val picture = remember(text) { SlipPaint.bitmap(text).asImageBitmap() }
    var gone by remember { mutableStateOf<Money?>(null) }
    var sure by remember { mutableStateOf(false) }
    fun failed(ok: Boolean) { if (!ok) Toast.makeText(ctx, R.string.share_failed, Toast.LENGTH_LONG).show() }

    Column(modifier) {
        ScreenTitle(w.name, weekText(week), nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 20.dp), Arrangement.spacedBy(12.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Segments(listOf("ml" to "മലയാളം", "en" to "English"), settings.slipLanguage) { v -> app.prefs.update { it.copy(slipLanguage = v) } }
            }
            Image(picture, text.describe(), Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.FillWidth)
            Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp)) {
                MainButton(stringResource(R.string.send_payslip), Modifier.weight(0.68f)) {
                    scope.launch { failed(Pictures.shareFile(ctx, "payslip.png", "image/png") { SlipPaint.bitmap(text).compress(Bitmap.CompressFormat.PNG, 100, it) }) }
                }
                SoftButton("PDF", Modifier.weight(0.32f)) { scope.launch { failed(Pictures.shareFile(ctx, "payslip.pdf", "application/pdf") { SlipPaint.pdf(text, it) }) } }
            }
            if (slip.due > 0) Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp)) {
                SoftButton(stringResource(R.string.paid_amount, Rupee.text(slip.due)), Modifier.weight(0.5f)) { sure = true }
                SoftButton(stringResource(R.string.other_amount), Modifier.weight(0.5f)) { nav.money(MoneyKind.PAID, worker, week.dates.last) }
            }

            Column {
                SectionLabel(stringResource(R.string.days_of_week))
                for (d in week.dates) {
                    if (d > today.toEpochDay()) break
                    val x = shop.day(worker, d)
                    CardRow(day(d).text(l), if (x == null) stringResource(R.string.no_mark) else if (x.absent) stringResource(R.string.absent) else x.parts.map { shop.siteName(it.site) }.distinct().joinToString(", "), { nav.day(worker, d) }) {
                        if (x != null && !x.absent) Text("${Span.hours(x.minutes)} h" + if (x.otMinutes > 0) " + ${Span.hours(x.otMinutes)}" else "", style = MaterialTheme.typography.titleSmall)
                        else Line(Ic.EDIT, 18.dp, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Column {
                SectionLabel(stringResource(R.string.money_of_week))
                slip.money.forEach { m ->
                    CardRow(stringResource(m.kind.label) + " · " + Rupee.text(m.amount), listOf(day(m.date).text(l), m.note).filter { it.isNotEmpty() }.joinToString(" · ")) {
                        RoundButton(Ic.BIN, stringResource(R.string.remove), MaterialTheme.colorScheme.primaryContainer) { gone = m }
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Choices(listOf(MoneyKind.ADVANCE, MoneyKind.BONUS, MoneyKind.CUT).map { it to "+ " + stringResource(it.label) }, null) { nav.money(it, worker, if (today.toEpochDay() in week.dates) 0 else week.dates.last) }
                }
            }
        }
    }
    gone?.let { m -> Sure(stringResource(R.string.remove_money, stringResource(m.kind.label), Rupee.text(m.amount)), stringResource(R.string.kept_in_history), stringResource(R.string.remove), { gone = null }) { app.store.update { Book.removeMoney(it, m.id, System.currentTimeMillis()) } } }
    if (sure) Sure(stringResource(R.string.paid_sure, w.name, Rupee.text(slip.due)), if (today < week.end) stringResource(R.string.week_not_over) else null, stringResource(R.string.yes_paid), { sure = false }) {
        app.store.update { Book.payAll(it, listOf(worker), week, today.toEpochDay()) }
    }
}
