package com.vstechlabs.crewroof.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.BuildConfig
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.data.AutoBackup
import com.vstechlabs.crewroof.data.Backup
import com.vstechlabs.crewroof.data.Lock
import com.vstechlabs.crewroof.data.PHONE
import com.vstechlabs.crewroof.logic.Book
import com.vstechlabs.crewroof.logic.ChangeKind
import com.vstechlabs.crewroof.logic.MoneyKind
import com.vstechlabs.crewroof.logic.Palette
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Span
import com.vstechlabs.crewroof.logic.Trade
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(app: App, shop: Shop, modifier: Modifier, onLanguage: (String) -> Unit, nav: Nav) {
    val p by app.prefs.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val l = locale()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Shop?>(null) }
    val today = currentDay()
    fun say(text: Int) = Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()

    val save = rememberLauncherForActivityResult(CreateDocument("application/zip")) { uri ->
        if (uri != null) { busy = true; scope.launch { say(if (Backup.save(app, uri)) R.string.backup_done else R.string.backup_failed); busy = false } }
    }
    val load = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) { busy = true; scope.launch { found = Backup.open(app, uri); if (found == null) say(R.string.restore_bad); busy = false } }
    }
    val folder = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) { busy = true; scope.launch { say(if (AutoBackup.start(app, uri)) R.string.auto_on else R.string.auto_failed); busy = false } }
    }
    val loadFolder = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) { busy = true; scope.launch { found = AutoBackup.open(app, uri); if (found == null) say(R.string.folder_bad); busy = false } }
    }
    fun launch(what: () -> Unit) = try { what() } catch (_: android.content.ActivityNotFoundException) { say(R.string.no_files_app) }

    Column(modifier) {
        ScreenTitle(stringResource(R.string.settings), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionLabel(stringResource(R.string.the_shop))
            CardRow(shop.name.ifEmpty { stringResource(R.string.shop_name) }, shop.phone.ifEmpty { stringResource(R.string.shop_name_note) }, nav::shop) { Line(Ic.EDIT, 20.dp, MaterialTheme.colorScheme.primary) }
            CardRow(stringResource(R.string.lists), stringResource(R.string.lists_note), nav::lists) { Line(Ic.NEXT, 20.dp, MaterialTheme.colorScheme.primary) }
            Panel {
                Text(stringResource(R.string.pay_day), style = MaterialTheme.typography.titleMedium)
                Choices(DayOfWeek.entries.map { it to it.getDisplayName(TextStyle.SHORT, l) }, shop.payDay) { v -> app.store.update { it.copy(payDay = v) } }
                Text(stringResource(R.string.pay_day_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Stepper(stringResource(R.string.full_day_is), "${Span.hours(shop.full)} h", { app.store.update { it.copy(full = (it.full - 30).coerceAtLeast(240)) } }) { app.store.update { it.copy(full = (it.full + 30).coerceAtMost(720)) } }
                Text(stringResource(R.string.full_day_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Column(Modifier.padding(top = 10.dp)) { CardRow(stringResource(R.string.defaults), stringResource(R.string.defaults_note), { nav.go("defaults/") }) { Line(Ic.NEXT, 20.dp, MaterialTheme.colorScheme.primary) } }
            SectionLabel(stringResource(R.string.records))
            val last = if (p.backup == 0L) stringResource(R.string.never_backed_up) else stringResource(R.string.last_backup, Instant.ofEpochMilli(p.backup).atZone(ZoneId.systemDefault()).toLocalDate().text(l, "d MMM yyyy"))
            CardRow(stringResource(if (busy) R.string.busy else R.string.backup), last, { if (!busy) launch { save.launch("crewroof-$today.zip") } })
            val auto = when {
                p.autoFolder.isEmpty() -> stringResource(R.string.auto_note)
                p.autoFailed -> stringResource(R.string.auto_failed)
                p.autoLast == 0L -> stringResource(R.string.auto_on)
                else -> stringResource(R.string.auto_last, Instant.ofEpochMilli(p.autoLast).atZone(ZoneId.systemDefault()).toLocalDateTime().format(java.time.format.DateTimeFormatter.ofPattern("d MMM, h:mm a", l)))
            }
            CardRow(stringResource(R.string.auto_backup), auto, { if (!busy) { if (p.autoFolder.isEmpty()) open = "auto" else open = "autooff" } }) { Switch(p.autoFolder.isNotEmpty(), null) }
            CardRow(stringResource(R.string.restore_folder), stringResource(R.string.restore_folder_note), { if (!busy) launch { loadFolder.launch(null) } })
            CardRow(stringResource(R.string.restore), stringResource(R.string.restore_note), { if (!busy) launch { load.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) } })
            CardRow(stringResource(R.string.history), stringResource(R.string.history_note), nav::history)

            CardRow(stringResource(R.string.lock), stringResource(R.string.lock_note), {
                if (!p.lock && !Lock.possible(ctx)) say(R.string.lock_none) else { app.lock.unlock(); app.prefs.update { it.copy(lock = !it.lock) } }
            }) { Switch(p.lock, null) }

            SectionLabel(stringResource(R.string.look))
            Panel {
                Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
                // Language names stay in their own script, so anyone can find their way back.
                Choices(listOf("" to stringResource(R.string.same_as_phone), "en" to "English", "ml" to "മലയാളം"), p.language, onPick = onLanguage)
            }
            Panel(Modifier.padding(top = 10.dp)) {
                Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
                val chosen = if (p.theme == PHONE && phoneColours) PHONE else Palette.find(p.theme).name
                val all = Palette.entries.map { Swatch(it.name, stringResource(it.title), rgb(it.deep), rgb(it.accent)) } + if (phoneColours) listOf(phone()) else emptyList()
                all.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { row.forEach { s -> ThemeDot(s, s.id == chosen, Modifier.weight(1f)) { app.prefs.update { it.copy(theme = s.id) } } }; repeat(3 - row.size) { Box(Modifier.weight(1f)) } }
                }
                Segments(listOf("SYSTEM" to stringResource(R.string.same_as_phone), "LIGHT" to stringResource(R.string.light), "DARK" to stringResource(R.string.dark)), p.dark) { v -> app.prefs.update { it.copy(dark = v) } }
            }

            // The same items in the same order as in the other apps.
            SectionLabel(stringResource(R.string.about))
            CardRow(stringResource(R.string.tips), onClick = { open = "tips" })
            CardRow(stringResource(R.string.whats_new), onClick = { open = "new" })
            CardRow(stringResource(R.string.safe), stringResource(R.string.safe_note), { open = "safe" })
            CardRow(stringResource(R.string.contact), CONTACT, { Links.mail(ctx) })
            CardRow(stringResource(R.string.updates), stringResource(R.string.version_is, "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"), { open = "updates" })
            CardRow(stringResource(if (PLAY_PUBLIC) R.string.rate else R.string.feedback), stringResource(R.string.opens_play), { Links.play(ctx) })
            CardRow(stringResource(R.string.licences), onClick = { open = "licences" })
        }
    }

    found?.let { b ->
        val lastDay = b.days.maxOfOrNull { it.date }?.let { day(it).text(l, "d MMM yyyy") } ?: "–"
        Sure(stringResource(R.string.restore_sure), stringResource(R.string.restore_has, b.workers.size, b.sites.size, Backup.photosFound(app, b), lastDay), stringResource(R.string.restore), { found = null }) {
            busy = true; app.lifecycleFree { say(if (Backup.apply(app, b)) R.string.restore_done else R.string.restore_failed); busy = false }
        }
    }
    val close = { open = null }
    when (open) {
        "auto" -> Sure(stringResource(R.string.auto_backup), stringResource(R.string.auto_how), stringResource(R.string.choose_folder), close) { launch { folder.launch(null) } }
        "autooff" -> Sure(stringResource(R.string.auto_stop), stringResource(R.string.auto_stop_note), stringResource(R.string.stop), close) { AutoBackup.stop(app) }
        "tips" -> Info(stringResource(R.string.tips), close) { Points(stringArrayResource(R.array.tips)) }
        "new" -> Info(stringResource(R.string.whats_new), close) { Releases(WhatsNew.HISTORY) }
        "safe" -> Info(stringResource(R.string.safe), close) { Points(stringArrayResource(R.array.safe)) }
        "updates" -> AlertDialog(
            close, title = { Text(stringResource(R.string.updates)) }, text = { Text(rich(stringResource(R.string.updates_text, BuildConfig.VERSION_NAME))) },
            confirmButton = { TextButton({ close(); Links.play(ctx) }) { Text(stringResource(R.string.open_play)) } }, dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
        )
        "licences" -> Info(stringResource(R.string.licences), close) {
            Points(stringArrayResource(R.array.licences))
            Text(remember { ctx.resources.openRawResource(R.raw.font_licence).use { it.reader().readText() } }, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** What the business does, and its name and number for payslips and photos. */
@Composable
fun ShopForm(app: App, shop: Shop, modifier: Modifier, nav: Nav) {
    var name by rememberSaveable { mutableStateOf(shop.name) }
    var phone by rememberSaveable { mutableStateOf(shop.phone) }
    var trade by rememberSaveable { mutableStateOf(shop.trade) }
    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(R.string.the_shop), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp)) {
            Panel {
                Field(stringResource(R.string.shop_name), name) { name = it }
                Field(stringResource(R.string.phone_number), phone, type = KeyboardType.Phone, last = true, hint = stringResource(R.string.phone_note)) { t -> phone = t.filter { it.isDigit() || it in "+ -" }.take(20) }
            }
            Panel(Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.trade), style = MaterialTheme.typography.titleSmall)
                Choices(Trade.entries.map { it to stringResource(it.label) }, trade) { trade = it }
                Text(stringResource(R.string.trade_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), trade != null) {
            app.store.update { s -> Book.setTrade(s.copy(name = name.trim(), phone = phone.trim()), trade ?: Trade.OTHER) }; nav.back()
        }
    }
}

/** The jobs and the kinds of work to choose from, as each business needs them. */
@Composable
fun ListsScreen(app: App, shop: Shop, modifier: Modifier, nav: Nav) = Column(modifier.imePadding()) {
    ScreenTitle(stringResource(R.string.lists), onBack = nav::back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        EditList(stringResource(R.string.list_roles), stringResource(R.string.new_role), shop.roles) { change -> app.store.update { it.copy(roles = change(it.roles)) } }
        EditList(stringResource(R.string.list_works), stringResource(R.string.new_work), shop.works) { change -> app.store.update { it.copy(works = change(it.works)) } }
        Text(stringResource(R.string.lists_keep), Modifier.padding(horizontal = 24.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun EditList(title: String, new: String, list: List<String>, onChange: ((List<String>) -> List<String>) -> Unit) = Panel {
    var typed by rememberSaveable { mutableStateOf("") }
    Text(title, style = MaterialTheme.typography.titleMedium)
    list.forEach { e ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            val name = word(e)
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (list.size > 1) RoundButton(Ic.BIN, stringResource(R.string.remove_name, name), MaterialTheme.colorScheme.primaryContainer) { onChange { Book.removeFrom(it, e) } }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(new, typed, Modifier.weight(1f), last = true) { typed = it }
        RoundButton(Ic.PLUS, stringResource(R.string.add_name, new), MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary, Book.entry(typed).isNotEmpty()) { onChange { Book.addTo(it, typed) }; typed = "" }
    }
}

/** Every correction, newest first. */
@Composable
fun HistoryScreen(shop: Shop, modifier: Modifier, nav: Nav) = Column(modifier) {
    val l = locale()
    ScreenTitle(stringResource(R.string.history), onBack = nav::back)
    if (shop.changes.isEmpty()) Empty(stringResource(R.string.no_history))
    androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)) {
        items(shop.changes.size) { i ->
            val c = shop.changes[i]
            val from = if (c.kind == ChangeKind.MONEY) MoneyKind.entries.find { c.from.startsWith(it.name + " ") }?.let { stringResource(it.label) + c.from.removePrefix(it.name) } ?: c.from else c.from
            CardRow(
                (shop.worker(c.worker)?.name ?: "–") + " · " + if (c.kind == ChangeKind.WAGE) stringResource(R.string.wage) else day(c.date).text(l),
                "$from → ${c.to}\n" + stringResource(R.string.changed_on, Instant.ofEpochMilli(c.at).atZone(ZoneId.systemDefault()).toLocalDateTime().format(java.time.format.DateTimeFormatter.ofPattern("d MMM, h:mm a", l))),
            )
        }
    }
}

/** Short points. "Title|text", or only the text. */
@Composable
fun Points(points: Array<String>) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    points.forEach { p ->
        if ('|' in p) Column {
            Text(p.substringBefore('|'), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(rich(p.substringAfter('|')), style = MaterialTheme.typography.bodyMedium)
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text("•"); Text(rich(p)) }
    }
}

@Composable
fun Releases(list: List<WhatsNew.Release>) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    list.forEach { r -> Text(r.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface); Points(stringArrayResource(r.lines)) }
}

private val Palette.title: Int
    get() = when (this) {
        Palette.STEEL -> R.string.theme_steel
        Palette.INDIGO -> R.string.theme_indigo
        Palette.OCEAN -> R.string.theme_ocean
        Palette.FOREST -> R.string.theme_forest
        Palette.PLUM -> R.string.theme_plum
        Palette.BRICK -> R.string.theme_brick
        Palette.GRAPHITE -> R.string.theme_graphite
        Palette.COPPER -> R.string.theme_copper
    }

private class Swatch(val id: String, val label: String, val deep: Color, val accent: Color)

@Composable
private fun phone(): Swatch {
    val c = if (android.os.Build.VERSION.SDK_INT >= 31) dynamicLightColorScheme(LocalContext.current) else MaterialTheme.colorScheme
    return Swatch(PHONE, stringResource(R.string.phone_theme), c.primary, c.tertiary)
}

/** The deep colour with a slice of the accent, as the app will show them. */
@Composable
private fun ThemeDot(s: Swatch, on: Boolean, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier.clip(MaterialTheme.shapes.small).selectable(on, role = Role.RadioButton, onClick = onClick).padding(vertical = 8.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
) {
    Box(Modifier.size(56.dp).border(3.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape).padding(6.dp).clip(CircleShape).background(s.deep), Alignment.CenterEnd) {
        Box(Modifier.fillMaxWidth(0.36f).fillMaxHeight().background(s.accent))
    }
    Text(s.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
fun Info(title: String, onClose: () -> Unit, content: @Composable () -> Unit) = AlertDialog(
    onClose, title = { Text(title) }, confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() } },
)
