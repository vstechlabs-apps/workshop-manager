package com.vstechlabs.crewroof.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.logic.PaperKind
import com.vstechlabs.crewroof.logic.Rupee
import com.vstechlabs.crewroof.logic.Shop

/** What isn't needed every hour. */
@Composable
fun MoreScreen(shop: Shop, modifier: Modifier, nav: Nav) = Column(modifier) {
    Text(stringResource(R.string.more_tab), Modifier.padding(horizontal = 20.dp, vertical = 14.dp), style = MaterialTheme.typography.headlineSmall)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        @Composable fun go(title: Int, note: String, icon: String, screen: String) = CardRow(stringResource(title), note, { nav.go(screen) }) { Line(icon, 24.dp, MaterialTheme.colorScheme.primary) }
        go(R.string.dues, stringResource(R.string.dues_note), Ic.CASH, "dues/")
        go(R.string.summary, stringResource(R.string.summary_note), Ic.CHART, "summary/")
        if (shop.usePapers) go(R.string.papers, stringResource(R.string.papers_note, shop.papers.count { it.kind == PaperKind.QUOTE }, shop.papers.count { it.kind == PaperKind.BILL }), Ic.PAPER, "papers/")
        if (shop.useTools) go(R.string.gallery, stringResource(R.string.gallery_note, shop.photos.size), Ic.PHOTOS, "gallery/")
        go(R.string.workers, stringResource(R.string.workers_note, shop.activeWorkers.size), Ic.PEOPLE, "workers/")
        go(R.string.settings, stringResource(R.string.settings_note), Ic.SETTINGS, "settings/")
    }
}

/** What the owner sets once: which parts are used, the margin on hired-in tools, and what stands on every bill. */
@Composable
fun DefaultsScreen(app: App, shop: Shop, modifier: Modifier, nav: Nav) {
    var percent by rememberSaveable { mutableStateOf(shop.marginPercent) }
    var margin by rememberSaveable { mutableStateOf(if (shop.margin == 0L) "" else if (shop.marginPercent) "${shop.margin}" else Rupee.typed(shop.margin)) }
    var address by rememberSaveable { mutableStateOf(shop.address) }
    var gstin by rememberSaveable { mutableStateOf(shop.gstin) }
    var pay by rememberSaveable { mutableStateOf(shop.payTo) }
    var terms by rememberSaveable { mutableStateOf(shop.terms) }
    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(R.string.defaults), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Text(stringResource(R.string.parts), style = MaterialTheme.typography.titleMedium)
                Part(stringResource(R.string.use_tools), shop.useTools) { v -> app.store.update { it.copy(useTools = v) } }
                Part(stringResource(R.string.use_papers), shop.usePapers) { v -> app.store.update { it.copy(usePapers = v) } }
                Text(stringResource(R.string.parts_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (shop.useTools) Panel {
                Text(stringResource(R.string.margin), style = MaterialTheme.typography.titleMedium)
                Segments(listOf(true to stringResource(R.string.margin_percent), false to stringResource(R.string.margin_rupees)), percent) { percent = it; margin = "" }
                if (percent) Field(stringResource(R.string.margin_percent), margin, type = KeyboardType.Number, last = true, hint = stringResource(R.string.margin_note)) { t -> margin = t.filter { it in '0'..'9' }.take(3) }
                else MoneyField(stringResource(R.string.margin_rupees), margin, last = true, hint = stringResource(R.string.margin_note)) { margin = it }
            }
            if (shop.usePapers) Panel {
                Text(stringResource(R.string.on_papers), style = MaterialTheme.typography.titleMedium)
                Field(stringResource(R.string.address), address) { address = it }
                Field("GSTIN", gstin) { t -> gstin = t.uppercase().filter { it.isLetterOrDigit() }.take(15) }
                Field(stringResource(R.string.pay_to), pay, hint = stringResource(R.string.pay_to_hint)) { pay = it }
                Field(stringResource(R.string.terms), terms, last = true, hint = stringResource(R.string.terms_hint)) { terms = it }
            }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            app.store.update { it.copy(marginPercent = percent, margin = (if (percent) margin.toLongOrNull() else Rupee.parse(margin)) ?: 0, address = address.trim(), gstin = gstin, payTo = pay.trim(), terms = terms.trim()) }
            nav.back()
        }
    }
}

@Composable
private fun Part(name: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Switch(on, null)
}
