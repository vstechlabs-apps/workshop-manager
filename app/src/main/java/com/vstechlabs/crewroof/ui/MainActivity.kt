package com.vstechlabs.crewroof.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vstechlabs.crewroof.App
import com.vstechlabs.crewroof.BuildConfig
import com.vstechlabs.crewroof.CrashLog
import com.vstechlabs.crewroof.R
import com.vstechlabs.crewroof.app
import com.vstechlabs.crewroof.logic.MoneyKind
import com.vstechlabs.crewroof.logic.Week
import java.util.Locale

class MainActivity : ComponentActivity() {
    /** The language picked in Settings, on every Android version. Only the language is overridden; the rest follows the phone. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val tag = base.app.prefs.settings.value.language
        if (tag.isNotEmpty()) applyOverrideConfiguration(Configuration().apply { setLocale(Locale.forLanguageTag(tag)) })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by app.prefs.settings.collectAsStateWithLifecycle()
            val dark = isDark(settings)
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT) else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
            }
            AppTheme(settings) {
                val open by app.lock.open.collectAsStateWithLifecycle()
                val keep = rememberSaveableStateHolder()
                // What was being typed is kept while the app is locked.
                if (settings.lock && !open) LockScreen(app) else keep.SaveableStateProvider("app") {
                    Root(app) { tag ->
                        if (tag != app.prefs.settings.value.language) { app.prefs.update { it.copy(language = tag) }; recreate() }
                    }
                    StartupDialogs(app)
                }
                LaunchedEffect(settings.lock) { if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!settings.lock) }
            }
        }
    }

    override fun onStart() { super.onStart(); app.lock.back() }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) app.lock.leave() }
}

/** The main screens. The gallery has a place in the bar only when the tools are switched off; otherwise it is under More. */
enum class Tab(val label: Int, val icon: String) {
    TODAY(R.string.today, Ic.TODAY), PAY(R.string.pay, Ic.CASH), SITES(R.string.sites, Ic.SITE), TOOLS(R.string.tools, Ic.TOOL), GALLERY(R.string.gallery, Ic.PHOTOS), MORE(R.string.more_tab, Ic.MORE)
}

/**
 * Where the user is: a list of screens as short texts, such as "slip/3/20450", which survives when Android closes the app.
 * The last one is shown, and Back takes it off.
 */
class Nav(private val stack: MutableState<ArrayList<String>>, private val forget: (String) -> Unit) {
    val at get() = stack.value.last()
    val home get() = stack.value.size == 1 && at == Tab.TODAY.name

    fun go(screen: String) { if (screen != at) stack.value = ArrayList(stack.value - screen + screen) }
    fun tab(t: Tab) { stack.value.filter { '/' in it }.forEach(forget); stack.value = if (t == Tab.TODAY) arrayListOf(t.name) else arrayListOf(Tab.TODAY.name, t.name) }
    fun back() { if (stack.value.size > 1) { forget(at); stack.value = ArrayList(stack.value.dropLast(1)) } }

    fun day(worker: Long, date: Long) = go("day/$worker/$date")
    fun slip(worker: Long, week: Week) = go("slip/$worker/${week.dates.last}")
    /** [worker] 0 = not chosen yet; [forDay] 0 = the week of the date itself. */
    fun money(kind: MoneyKind, worker: Long = 0, forDay: Long = 0) = go("money/${kind.name}/$worker/$forDay")
    fun worker(id: Long) = go("worker/$id")
    fun editWorker(id: Long = 0) = go("editworker/$id")
    fun site(id: Long) = go("site/$id")
    fun editSite(id: Long = 0) = go("editsite/$id")
    /** Leaves this screen for another one, so that Back doesn't return to it. */
    fun swap(screen: String) { back(); go(screen) }
    /** Leaves every screen that was opened after [screen], such as those of something that was just deleted. */
    fun backTo(screen: String) { while (at != screen && stack.value.size > 1) back() }
    fun tool(id: Long) = go("tool/$id")
    fun editTool(id: Long = 0) = go("edittool/$id")
    /** [tool] 0 = to be chosen; [site] -1 = to be chosen. */
    fun move(tool: Long, site: Long) = go("move/$tool/$site")
    fun stay(id: Long) = go("stay/$id")
    fun spend(site: Long, id: Long = 0) = go("spend/$site/$id")
    fun receipt(site: Long) = go("receipt/$site")
    fun paper(id: Long) = go("paper/$id")
    fun editPaper(id: Long = 0) = go("editpaper/$id")
    fun item(paper: Long, at: Int) = go("item/$paper/$at")
    fun settings() = go("settings/")
    fun shop() = go("shop/")
    fun lists() = go("lists/")
    fun history() = go("history/")
}

@Composable
private fun Root(app: App, onLanguage: (String) -> Unit) {
    val shop by app.store.shop.collectAsStateWithLifecycle()
    val today = currentDay()
    val states = rememberSaveableStateHolder()
    val stack = rememberSaveable { mutableStateOf(arrayListOf(Tab.TODAY.name)) }
    val nav = remember { Nav(stack) { states.removeState(it) } }
    /** The day and the week being looked at; 0 = now, so after midnight the app moves on by itself. */
    var date by rememberSaveable { mutableLongStateOf(0L) }
    var weekEnd by rememberSaveable { mutableLongStateOf(0L) }
    val week = Week.of(if (weekEnd == 0L) today else day(weekEnd), shop.payDay)

    BackHandler(!nav.home) { nav.back() }
    Scaffold(
        bottomBar = {
            if ('/' !in nav.at) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.filter { it != if (shop.useTools) Tab.GALLERY else Tab.TOOLS }.forEach { t ->
                    val on = nav.at == t.name
                    NavigationBarItem(
                        on, { nav.tab(t) }, { Line(t.icon, 24.dp, if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) },
                        label = { Label(stringResource(t.label), style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    )
                }
            }
        },
    ) { pad ->
        val m = Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)
        Crossfade(nav.at, animationSpec = tween(140), label = "screen") { at ->
            states.SaveableStateProvider(at) {
                val p = at.split('/')
                fun id(i: Int) = p[i].toLong()
                when (p[0]) {
                    Tab.TODAY.name -> TodayScreen(app, shop, if (date == 0L) today else day(date), today, m, { date = if (it == today) 0L else it.toEpochDay() }, nav)
                    Tab.PAY.name -> PayScreen(app, shop, week, today, m, { weekEnd = if (today.toEpochDay() in it.dates) 0L else it.dates.last }, nav)
                    Tab.SITES.name -> SitesScreen(shop, m, nav)
                    Tab.GALLERY.name -> GalleryScreen(app, shop, m, null)
                    Tab.TOOLS.name -> ToolsScreen(shop, today, m, nav)
                    Tab.MORE.name -> MoreScreen(shop, m, nav)
                    "gallery" -> GalleryScreen(app, shop, m, nav::back)
                    "workers" -> WorkersScreen(shop, m, nav)
                    "tool" -> ToolScreen(app, shop, id(1), today, m, nav)
                    "edittool" -> ToolForm(app, shop, id(1), today, m, nav)
                    "move" -> MoveScreen(app, shop, id(1), id(2), today, m, nav)
                    "stay" -> StayScreen(app, shop, id(1), today, m, nav)
                    "spend" -> SpendForm(app, shop, id(1), id(2), today, m, nav)
                    "editrate" -> RateForm(app, shop, id(1), id(2), m, nav)
                    "measure" -> MeasureScreen(shop, id(1), m, nav)
                    "part" -> PartForm(app, shop, id(1), p[2].toInt(), m, nav)
                    "receipt" -> ReceiptForm(app, shop, id(1), today, m, nav)
                    "papers" -> PapersScreen(shop, m, nav)
                    "paper" -> PaperScreen(app, shop, id(1), today, m, nav)
                    "editpaper" -> PaperForm(app, shop, id(1), today, m, nav)
                    "item" -> ItemForm(app, shop, id(1), p[2].toInt(), m, nav)
                    "summary" -> SummaryScreen(shop, today, m, nav)
                    "dues" -> DuesScreen(app, shop, today, m, nav)
                    "defaults" -> DefaultsScreen(app, shop, m, nav)
                    "day" -> DayScreen(app, shop, id(1), id(2), m, nav)
                    "slip" -> SlipScreen(app, shop, id(1), Week.of(day(id(2)), shop.payDay), today, m, nav)
                    "money" -> MoneyScreen(app, shop, MoneyKind.valueOf(p[1]), id(2), id(3), today, m, nav)
                    "worker" -> WorkerScreen(shop, id(1), today, m, nav)
                    "editworker" -> WorkerForm(app, shop, id(1), today, m, nav)
                    "site" -> SiteScreen(app, shop, id(1), today, m, nav)
                    "editsite" -> SiteForm(app, shop, id(1), m, nav)
                    "shop" -> ShopForm(app, shop, m, nav)
                    "lists" -> ListsScreen(app, shop, m, nav)
                    "history" -> HistoryScreen(shop, m, nav)
                    else -> SettingsScreen(app, shop, m, onLanguage, nav)
                }
            }
        }
    }
}

/** A saved crash report first, otherwise the one-time What's new. */
@Composable
private fun StartupDialogs(app: App) {
    var crash by remember { mutableStateOf(CrashLog.read(app)) }
    var news by remember {
        val list = WhatsNew.since(app.prefs.whatsNewSeen)
        app.prefs.whatsNewSeen = BuildConfig.VERSION_CODE
        mutableStateOf(list)
    }
    val report = crash
    if (report != null) {
        val close = { CrashLog.clear(app); crash = null }
        AlertDialog(
            onDismissRequest = close, title = { Text(stringResource(R.string.crash_title)) }, text = { Text(stringResource(R.string.crash_text)) },
            confirmButton = {
                TextButton({ app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Crash details", report)); close() }) { Text(stringResource(R.string.crash_copy)) }
            },
            dismissButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        )
    } else if (news.isNotEmpty()) AlertDialog(
        onDismissRequest = { news = emptyList() }, title = { Text(stringResource(R.string.whats_new)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Releases(news) } },
        confirmButton = { TextButton({ news = emptyList() }) { Text(stringResource(R.string.ok)) } },
    )
}
