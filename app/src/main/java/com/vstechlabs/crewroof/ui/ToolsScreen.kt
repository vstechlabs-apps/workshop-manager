package com.vstechlabs.crewroof.ui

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
import com.vstechlabs.crewroof.logic.Rupee
import com.vstechlabs.crewroof.logic.Shop
import com.vstechlabs.crewroof.logic.Stay
import com.vstechlabs.crewroof.logic.Tool
import com.vstechlabs.crewroof.logic.Yard
import java.time.LocalDate

fun Tool.title() = listOf(name, code).filter { it.isNotEmpty() }.joinToString(" ")

/** Every tool, grouped by where it is now. */
@Composable
fun ToolsScreen(shop: Shop, today: LocalDate, modifier: Modifier, nav: Nav) = Column(modifier) {
    val now = today.toEpochDay()
    TabTitle(stringResource(R.string.tools), stringResource(R.string.add_tool)) { nav.editTool() }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        val active = shop.tools.filter { it.active }
        if (active.isEmpty()) Empty(stringResource(R.string.no_tools))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Yard.forgotten(shop).forEach { t -> Warning(stringResource(R.string.tool_forgotten, t.title(), shop.siteName(Yard.place(shop, t.id))), stringResource(R.string.move_it)) { nav.move(t.id, Shop.WORKSHOP) } }
            Yard.dueBack(shop, now).forEach { t -> Warning(stringResource(R.string.tool_due, t.title(), day(t.back).text(locale())), stringResource(R.string.open_it)) { nav.tool(t.id) } }
        }
        active.groupBy { Yard.place(shop, it.id) }.toSortedMap(compareBy { if (it == Shop.WORKSHOP) Long.MAX_VALUE else it }).forEach { (place, list) ->
            SectionLabel(shop.siteName(place) + " · " + list.size)
            list.forEach { t ->
                val y = Yard.at(shop, t.id)
                CardRow(t.title(), if (y == null) (if (t.hired) stringResource(R.string.hired_in) else null) else stringResource(R.string.since, day(y.from).text(locale(), "d MMM"), Yard.days(shop, y, now)), { nav.tool(t.id) }) {
                    if (t.hired) Tag(stringResource(R.string.hired_in)) else Text(stringResource(R.string.per_day, Rupee.text(y?.rent ?: t.rent)), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        val away = shop.tools.filter { !it.active }
        if (away.isNotEmpty()) { SectionLabel(stringResource(R.string.tools_gone)); away.forEach { t -> CardRow(t.title(), null, { nav.tool(t.id) }) } }
    }
    if (shop.tools.any { it.active }) MainButton(stringResource(R.string.move_tools), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { nav.move(0, -1) }
}

/** One time a tool was at a site. The rent shows only where the site has it on its bill. */
@Composable
fun StayRow(shop: Shop, y: Stay, today: Long, title: String, rent: Boolean, onClick: () -> Unit) {
    val l = locale(); val days = Yard.days(shop, y, today)
    CardRow(title, day(y.from).text(l, "d MMM") + " – " + (if (y.to == 0L) stringResource(R.string.now) else day(y.to).text(l, "d MMM")) + " · " + stringResource(R.string.days_n, "$days"), onClick) {
        if (rent) Text(if (y.rent == 0L) stringResource(R.string.no_rent) else Rupee.text(y.rent * days), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
fun ToolScreen(app: App, shop: Shop, id: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    val t = shop.tool(id) ?: return
    val now = today.toEpochDay()
    Column(modifier) {
        ScreenTitle(t.title(), stringResource(if (t.hired) R.string.hired_in else R.string.own_tool), nav::back) { RoundButton(Ic.EDIT, stringResource(R.string.edit)) { nav.editTool(id) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Pair2(stringResource(R.string.is_at), shop.siteName(Yard.place(shop, id)), strong = true)
                if (t.hired) Pair2(stringResource(R.string.we_pay), Rupee.text(t.cost))
                Pair2(stringResource(R.string.client_rent), Rupee.text(Yard.rent(shop, t)))
                if (t.hired && t.back > 0) Pair2(stringResource(R.string.return_by), day(t.back).text(locale()))
                if (t.note.isNotEmpty()) Text(t.note, style = MaterialTheme.typography.bodyMedium)
            }
            val stays = shop.stays.filter { it.tool == id }.sortedByDescending { it.from }
            if (stays.isNotEmpty()) Column { SectionLabel(stringResource(R.string.where_it_was)); stays.forEach { y -> StayRow(shop, y, now, shop.siteName(y.site), shop.site(y.site)?.rent == true) { nav.stay(y.id) } } }
        }
        if (t.active) MainButton(stringResource(R.string.move_it), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) { nav.move(id, -1) }
    }
}

@Composable
fun ToolForm(app: App, shop: Shop, id: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    val old = shop.tool(id)
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    /** Null = the next free one for the name. */
    var code by rememberSaveable { mutableStateOf(old?.code) }
    var hired by rememberSaveable { mutableStateOf(old?.hired ?: false) }
    var rate by rememberSaveable { mutableStateOf(old?.let { Rupee.typed(if (it.hired) it.cost else it.rent) } ?: "") }
    var back by rememberSaveable { mutableLongStateOf(old?.back ?: 0) }
    var note by rememberSaveable { mutableStateOf(old?.note ?: "") }
    var active by rememberSaveable { mutableStateOf(old?.active ?: true) }
    var calendar by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val paise = if (rate.isEmpty()) 0 else Rupee.parse(rate) ?: 0
    val own = code ?: if (name.isBlank()) "" else Yard.code(shop, name)
    val t = Tool(id, name.trim(), own.trim(), hired, if (hired) 0 else paise, if (hired) paise else 0, if (hired) back else 0, note.trim(), active)
    Column(modifier.imePadding()) {
        ScreenTitle(stringResource(if (old == null) R.string.add_tool else R.string.edit), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Field(stringResource(R.string.tool_name), name) { name = it }
                Field(stringResource(R.string.tool_code), own, hint = stringResource(R.string.tool_code_hint)) { code = it }
                Segments(listOf(false to stringResource(R.string.own_tool), true to stringResource(R.string.hired_in)), hired) { hired = it }
                if (hired) {
                    MoneyField(stringResource(R.string.we_pay), rate) { rate = it }
                    Pair2(stringResource(R.string.client_rent), Rupee.text(Yard.rent(shop, t)))
                } else MoneyField(stringResource(R.string.rent_per_day), rate, hint = stringResource(R.string.rent_hint)) { rate = it }
                Field(stringResource(R.string.note), note, last = true, hint = if (hired) stringResource(R.string.hired_from_hint) else null) { note = it }
            }
            if (hired) CardRow(stringResource(R.string.return_by), if (back == 0L) stringResource(R.string.no_date) else day(back).text(locale()), { calendar = true }) { Line(Ic.DATE, 22.dp, MaterialTheme.colorScheme.primary) }
            if (old != null) Panel {
                Text(stringResource(R.string.still_have), style = MaterialTheme.typography.titleSmall)
                Segments(listOf(true to stringResource(R.string.yes), false to stringResource(R.string.no_longer)), active) { active = it }
                if (Yard.canDelete(shop, id)) TextButton({ sure = true }) { Text(stringResource(R.string.delete)) }
            }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), t.name.isNotEmpty()) { app.store.update { Yard.saveTool(it, t, today.toEpochDay()) }; nav.back() }
    }
    if (calendar) PickDate(if (back == 0L) today else day(back), today.plusYears(1), { calendar = false }) { back = it.toEpochDay() }
    if (sure) Sure(stringResource(R.string.delete_name, name), null, stringResource(R.string.delete), { sure = false }) { nav.back(); nav.back(); app.store.update { Yard.delete(it, id) } }
}

/** Which tools, where to, and on what day. */
@Composable
fun MoveScreen(app: App, shop: Shop, tool: Long, site: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    var chosen by rememberSaveable { mutableStateOf(if (tool == 0L) arrayListOf<Long>() else arrayListOf(tool)) }
    var to by rememberSaveable { mutableLongStateOf(site) }
    var date by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var calendar by remember { mutableStateOf(false) }
    /** Not before the chosen tools came to where they are, or what is already counted there would be lost. */
    val first = shop.stays.filter { it.tool in chosen }.maxOfOrNull { maxOf(it.from, it.to) } ?: 0
    val at = maxOf(date, first)
    Column(modifier) {
        ScreenTitle(stringResource(R.string.move_tools), onBack = nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Panel {
                Text(stringResource(R.string.which_tools), style = MaterialTheme.typography.titleSmall)
                val list = shop.tools.filter { it.active && (to == -1L || Yard.place(shop, it.id) != to || it.id in chosen) }
                if (list.isEmpty()) Text(stringResource(R.string.no_tools), color = MaterialTheme.colorScheme.onSurfaceVariant)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { t -> Pill(t.title(), t.id in chosen) { chosen = ArrayList(if (t.id in chosen) chosen - t.id else chosen + t.id) } }
                }
            }
            Panel {
                Text(stringResource(R.string.where_to), style = MaterialTheme.typography.titleSmall)
                Choices((listOf(Shop.WORKSHOP) + shop.sites.filter { !it.done }.map { it.id }).map { it to shop.siteName(it) }, to) { to = it }
            }
            CardRow(stringResource(R.string.date), day(at).text(locale(), "EEEE, d MMMM"), { calendar = true }) { Line(Ic.DATE, 22.dp, MaterialTheme.colorScheme.primary) }
            Text(stringResource(R.string.move_note), Modifier.padding(horizontal = 24.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        MainButton(stringResource(R.string.move_n, chosen.size), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), chosen.isNotEmpty() && to >= 0) { app.store.update { Yard.move(it, chosen, to, at) }; nav.back() }
    }
    if (calendar) PickDate(day(at), today, { calendar = false }) { date = it.toEpochDay() }
}

/** Puts right the days or the rent of one stay, for this site only. */
@Composable
fun StayScreen(app: App, shop: Shop, id: Long, today: LocalDate, modifier: Modifier, nav: Nav) {
    val y = shop.stays.find { it.id == id } ?: return
    var rent by rememberSaveable { mutableStateOf(Rupee.typed(y.rent)) }
    var from by rememberSaveable { mutableLongStateOf(y.from) }
    var to by rememberSaveable { mutableLongStateOf(y.to) }
    var calendar by remember { mutableStateOf(0) }
    var sure by remember { mutableStateOf(false) }
    val new = y.copy(from = from, to = to, rent = if (rent.isEmpty()) 0 else Rupee.parse(rent) ?: y.rent)
    val days = Yard.days(shop, new, today.toEpochDay())
    /** Another stay of the same tool on one of these days would charge a day twice. */
    val clash = shop.stays.any { it.tool == y.tool && it.id != y.id && it.from <= (if (to == 0L) Long.MAX_VALUE else to) && from <= (if (it.to == 0L) Long.MAX_VALUE else it.to) }
    Column(modifier.imePadding()) {
        ScreenTitle(shop.tool(y.tool)?.title().orEmpty(), shop.siteName(y.site), nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            Column {
                CardRow(stringResource(R.string.first_day), day(from).text(locale()), { calendar = 1 }) { Line(Ic.DATE, 22.dp, MaterialTheme.colorScheme.primary) }
                if (to != 0L) CardRow(stringResource(R.string.last_day), day(to).text(locale()), { calendar = 2 }) { Line(Ic.DATE, 22.dp, MaterialTheme.colorScheme.primary) }
            }
            Panel {
                MoneyField(stringResource(R.string.rent_this_site), rent, last = true, hint = stringResource(R.string.zero_free)) { rent = it }
                if (y.cost > 0) Pair2(stringResource(R.string.we_pay), Rupee.text(y.cost))
                Pair2(stringResource(R.string.days_n, "$days"), Rupee.text(new.rent * days), strong = true)
                if (clash) Text(stringResource(R.string.days_clash), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            TextButton({ sure = true }, Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.never_there)) }
        }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), !clash && (to == 0L || to >= from)) { app.store.update { Yard.saveStay(it, new) }; nav.back() }
    }
    if (calendar != 0) PickDate(day(if (calendar == 1) from else to), today, { calendar = 0 }) { if (calendar == 1) from = it.toEpochDay() else to = it.toEpochDay() }
    if (sure) Sure(stringResource(R.string.never_there_sure), null, stringResource(R.string.remove), { sure = false }) { nav.back(); app.store.update { Yard.removeStay(it, id) } }
}
