package com.vstechlabs.crewroof

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.IdlingPolicies
import com.vstechlabs.crewroof.data.AutoBackup
import com.vstechlabs.crewroof.data.Backup
import com.vstechlabs.crewroof.data.PHONE
import com.vstechlabs.crewroof.data.Pictures
import com.vstechlabs.crewroof.data.Prefs
import com.vstechlabs.crewroof.data.Store
import com.vstechlabs.crewroof.logic.*
import com.vstechlabs.crewroof.ui.MainActivity
import com.vstechlabs.crewroof.ui.PaperText
import com.vstechlabs.crewroof.ui.measureMessage
import com.vstechlabs.crewroof.ui.SheetPaint
import com.vstechlabs.crewroof.ui.SlipPaint
import com.vstechlabs.crewroof.ui.SlipText
import com.vstechlabs.crewroof.ui.WhatsNew
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** Made-up people only: this repo is public. */
private object Sample {
    val today: LocalDate = LocalDate.now()
    val t = today.toEpochDay()

    fun shop(photos: List<Photo> = emptyList()): Shop {
        var s = Book.setTrade(Shop(name = "Sample Engineering Works", phone = "00000 00000", photos = photos), Trade.WELDING)
        for ((n, r, w) in listOf(Triple("Suresh", Role.WELDER, 1100L), Triple("Anil", Role.FABRICATOR, 1100L), Triple("Rajesh", Role.WELDER, 1000L), Triple("Shibu", Role.HELPER, 800L), Triple("Biju", Role.HELPER, 800L)))
            s = Book.saveWorker(s, Worker(0, n, r, w * 100, 130_00), 1, t)
        s = Book.saveSite(s, Site(0, "Thomas", Work.CAR_PORCH, "Aluva")); s = Book.saveSite(s, Site(0, "Joseph", Work.GATE, "Kalamassery", labourOnly = true)); s = Book.saveSite(s, Site(0, "Varghese", Work.SHED, done = true))
        for (d in t - 12..t) {
            s = Book.assign(s, listOf(1, 2, 4), d, 6, 1); s = Book.assign(s, listOf(3), d, 7, 1)
            s = Book.setDay(s, Book.newDay(s, 5, d, listOf(Part(7, 240), Part(0, 240)))!!, 1)
        }
        s = Book.setDay(s, s.day(2, t)!!.let { it.copy(parts = listOf(Part(6, 480, 120))) }, 2); s = Book.assign(s, listOf(4), t, null, 3)
        s = Book.addMoney(s, 1, MoneyKind.ADVANCE, t, t, 1000_00, "Diesel"); s = Book.addMoney(s, 4, MoneyKind.ADVANCE, t, t, 12000_00, ""); s = Book.addMoney(s, 3, MoneyKind.BONUS, t, t, 200_00, "")
        val w = Tool(0, "Welding machine", "W-01", rent = 300_00); s = Yard.saveTool(s, w, t); s = Yard.saveTool(s, w.copy(name = "Grinder", code = "G-01", rent = 100_00), t); s = Yard.saveTool(s, Tool(0, "Scaffolding", hired = true, cost = 400_00, back = t - 1), t)
        val ids = s.tools.map { it.id }; s = Yard.move(s, ids.take(1), 6, t - 11); s = Yard.move(s, ids.drop(1), 7, t - 4)
        s = Book.saveSite(s, s.site(6)!!.copy(price = 185000_00)); s = Office.addSpend(s, Spend(0, 6, SpendKind.MATERIAL, t - 3, "Square tube 80×40", "14 lengths", 42800_00, false)); s = Office.addSpend(s, Spend(0, 7, SpendKind.TRANSPORT, t - 2, "Lorry", "", 1500_00, true)); s = Office.addReceipt(s, Receipt(0, 6, t - 9, 60000_00, "Advance"))
        s = Office.save(s, Paper(0, PaperKind.QUOTE, 0, "Mary", "Edappally", Work.GATE, t, listOf(Item("Sliding gate, MS 80×40", Units.SQFT, "12 x 6", 7200, 650_00), Item("Window grill, ring design", Units.SQFT, "48", 4800, 320_00), Item("Staircase railing, SS", Units.RFT, "22", 2200, 1100_00), Item("Transport", Units.LUMP, "", 100, 1500_00)), gst = 18))
        return Book.payAll(s, listOf(1, 2), Week.of(today, s.payDay).before(), t)
    }
}

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ScreensTest {
    @get:Rule(order = 0) val watchdog = Watchdog(150)
    // Without this the screens' background work goes on in a wrong thread after a pause, which no phone does.
    @get:Rule(order = 1) val rule = createEmptyComposeRule(StandardTestDispatcher())
    private val app get() = RuntimeEnvironment.getApplication() as App
    private lateinit var activity: MainActivity
    private var scenario: ActivityScenario<MainActivity>? = null
    private val shop get() = app.store.shop.value

    /** Android remembers the folders of the first test's app for good; each test has an app of its own. */
    @Before fun fresh() {
        // A blinking cursor keeps Compose busy for ever, so the clock is moved by hand.
        IdlingPolicies.setMasterPolicyTimeout(4, TimeUnit.SECONDS); rule.mainClock.autoAdvance = false
        FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.let { (it.get(null) as MutableMap<*, *>).clear() }
    }
    @After fun close() { scenario?.close() }

    private fun fill(s: Shop) { app.store.update { s }; app.store.settle() }
    private fun launch() = ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java))
    private fun start() { scenario = launch().also { s -> s.onActivity { activity = it } }; idle() }
    private fun idle() = repeat(3) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); rule.mainClock.advanceTimeBy(120) }
    private fun until(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!ok()) { if (System.currentTimeMillis() > end) throw AssertionError("Waited in vain for: $what\nOn screen: ${onScreen()}"); idle(); Thread.sleep(5) }
        idle()
    }
    private fun onScreen() = rule.onAllNodes(SemanticsMatcher("text") { SemanticsProperties.Text in it.config }).fetchSemanticsNodes().joinToString(" | ") { n -> n.config[SemanticsProperties.Text].joinToString() }
    private fun nodes(t: String, part: Boolean = false) = rule.onAllNodesWithText(t, substring = part)
    private fun see(t: String, part: Boolean = false) = until("\"$t\"") { nodes(t, part).fetchSemanticsNodes().isNotEmpty() }
    private fun gone(t: String) = until("no \"$t\"") { nodes(t).fetchSemanticsNodes().isEmpty() }
    /** Presses it wherever it is on the page: performScrollTo never ends while the clock is moved by hand. */
    private fun SemanticsNodeInteraction.go() { performSemanticsAction(SemanticsActions.OnClick); idle() }
    private fun tap(t: String, part: Boolean = false) { see(t, part); nodes(t, part).onFirst().go() }
    private fun tapLast(t: String) { see(t); nodes(t).onLast().go() }
    private fun icon(d: String) { until("the button \"$d\"") { rule.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty() }; rule.onAllNodesWithContentDescription(d).onFirst().go() }
    private fun type(label: String, t: String) { see(label); rule.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(t); idle() }

    /** Paints the screen as the phone would, checks that something is on it, and keeps the picture for a look. */
    private fun paint(name: String, colours: Int = 5) {
        idle(); val v = activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        assertTrue("an empty screen", (0 until 900).map { b.getPixel(it % 30 * (b.width - 1) / 29, it / 30 * (b.height - 1) / 29) }.toSet().size >= colours); keep(b, name)
    }
    private fun keep(b: Bitmap, name: String) { File("build/screens").mkdirs(); File("build/screens/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    private fun jpeg(colour: Int, w: Int = 900, h: Int = 1200) = ByteArrayOutputStream().also { o -> Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }.compress(Bitmap.CompressFormat.JPEG, 90, o) }.toByteArray()
    private fun picked(name: String, bytes: ByteArray): Uri = Uri.parse("content://phone/$name").also { shadowOf(app.contentResolver).registerInputStreamSupplier(it) { ByteArrayInputStream(bytes) } }

    // ---- a first week, from an empty app

    @Test fun firstDay() {
        start(); see("Start here"); paint("01-empty")
        tap("Your business"); nodes("Save").onFirst().assertIsNotEnabled(); type("Business name", "Sample Works"); type("Phone number", "00-00x"); tap("Welding and fabrication"); tap("Save"); assertEquals(Trade.WELDING.roles, shop.roles); assertEquals("Sample Works" to "00-00", shop.name to shop.phone)
        tap("Add a worker"); nodes("Save").onFirst().assertIsNotEnabled(); type("Name", "Biju"); tap("Helper"); type("Wage per day", "800"); type("Overtime per hour", "100"); paint("02-worker-form"); tap("Save")
        assertEquals(Worker(1, "Biju", Role.HELPER, 800_00, 100_00), shop.workers.single()); see("Not marked yet: 1")
        tap("Sites"); see("No running sites"); icon("Add a site"); type("Client", "Joseph"); type("Place", "Kalamassery"); tap("Grill"); tap("Labour only"); tap("Save"); see("Joseph · Grill")
        tap("Today"); tap("Biju"); see("Where?"); paint("03-choose-place"); tap("Joseph · Grill"); gone("Not marked yet: 1")
        assertEquals(listOf(Part(2, 480)), shop.day(1, Sample.t)!!.parts)
        tap("Biju"); see("Full day"); icon("More: Overtime"); icon("More: Overtime"); see("₹900"); tap("Also worked at another place"); paint("04-day"); assertEquals(listOf(Part(2, 240, 60), Part(0, 240)), shop.day(1, Sample.t)!!.parts)
        icon("Less: Hours"); icon("More: Hours"); icon("Remove"); tap("Half day"); tap("Absent"); see("Absent"); tap("Full day"); type("Wage per day", "850"); see("₹850"); assertEquals(850_00L, shop.day(1, Sample.t)!!.wage); assertEquals(800_00L, shop.worker(1)!!.wage)
        tap("Clear this day"); see("Not marked yet: 1"); assertTrue(shop.days.isEmpty())
        icon("Earlier"); gone("Pay day"); icon("Later"); tap("Biju"); tapLast("Absent"); assertTrue(shop.day(1, Sample.t)!!.absent)
    }

    @Test fun payDay() {
        fill(Sample.shop()); start(); paint("05-today"); tap("Pay"); see("Left to pay"); paint("06-pay")
        val week = Week.of(Sample.today, shop.payDay); val due = Pay.slips(shop, week).filter { it.due > 0 }
        tap("Rajesh"); see("Send payslip"); paint("07-slip"); tap("Send payslip"); until("the share sheet") { shadowOf(activity).nextStartedActivity?.action == Intent.ACTION_CHOOSER }
        // Robolectric has no PDF maker, so here the app must say that it didn't work. The release check makes a real one.
        tap("PDF"); until("the toast") { ShadowToast.getTextOfLatestToast() == "It could not be shared" }
        tap("English"); assertEquals("en", app.prefs.settings.value.slipLanguage); tap("Other amount"); see("Not paid out yet"); type("Amount", "100"); tap("Save"); assertEquals(100_00L, Pay.slip(shop, shop.worker(3)!!, week).paid)
        tap("+ Bonus"); type("Amount", "50"); type("Note (optional)", "Onam"); tap("Save"); see("Bonus · ₹50"); icon("Remove"); see("The change stays in the history"); tapLast("Remove")
        tap("Paid ₹", part = true); tap("Yes, paid"); see("Paid · ₹100"); assertEquals(0L, Pay.slip(shop, shop.worker(3)!!, week).due); icon("Back")
        tap("Mark ", part = true); see("Paid ₹", part = true); tap("Yes, paid"); until("nothing left") { Pay.slips(shop, week).all { it.due == 0L } }; assertEquals(due.size, shop.money.filter { it.kind == MoneyKind.PAID && it.forDay == week.dates.last }.map { it.worker }.toSet().size)
        see("To cut next week"); paint("08-paid"); icon("Earlier"); see("Paid"); icon("Later")
    }

    @Test fun advance() {
        fill(Sample.shop()); start(); tap("Cash advance"); nodes("Save").onFirst().assertIsNotEnabled(); tap("Anil"); type("Amount", "15000x"); see("₹15,000"); see("More than is earned so far", part = true); paint("09-advance"); tap("Save")
        assertEquals(15000_00L, shop.money.last().amount); see("Cash advance")
    }

    @Test fun workersAndSites() {
        fill(Sample.shop()); start(); tap("More"); paint("24-more"); tap("Workers"); paint("10-workers"); tap("Rajesh"); see("Not paid out yet"); icon("Earlier"); icon("Later"); paint("11-worker"); icon("Edit"); type("Wage per day", "1200"); see("Use the new rate"); tap("This whole week"); tap("Save")
        assertEquals(1200_00L, shop.day(3, Sample.t)!!.wage); assertEquals(1000_00L, shop.day(3, Sample.t - 12)!!.wage); icon("Edit"); tap("Left"); tap("Save"); icon("Back"); see("Left")
        icon("Add a worker"); type("Name", "Extra"); type("Wage per day", "1"); tap("Save"); tap("Extra"); icon("Edit"); tap("Delete"); tapLast("Delete"); gone("Extra")
        icon("Back"); tap("Sites"); paint("12-sites"); tap("Thomas · Car porch"); see("Profit so far"); paint("13-site"); tap("Mark as finished"); see("Open again"); tap("Open again"); icon("Edit"); type("Note (optional)", "Second floor"); tap("Save"); see("Second floor"); icon("Back"); tap("Finished"); tap("Varghese · Shed"); icon("Edit"); tap("Delete"); tapLast("Delete"); assertEquals(2, shop.sites.size)
    }

    @Test fun ownLists() {
        start(); icon("Settings"); tap("Jobs and kinds of work"); type("New job", "Tile layer"); icon("Add: New job"); type("New kind of work", "Bathroom"); icon("Add: New kind of work"); assertEquals("Tile layer" to "Bathroom", shop.roles.last() to shop.works.last()); paint("19-lists")
        icon("Remove Helper"); assertEquals(listOf(Role.WORKER, "Tile layer"), shop.roles); icon("Back"); icon("Back"); tap("Add a worker"); type("Name", "Manu"); tap("Tile layer"); type("Wage per day", "900"); tap("Save"); assertEquals("Tile layer", shop.workers.single().role)
        tap("More"); tap("Workers"); see("Tile layer"); app.store.update { it.copy(roles = listOf(Role.WORKER)) }; tap("Manu"); icon("Edit"); see("Tile layer")
    }

    @Test fun everyBuiltInEntryHasItsWords() { for (e in Trade.entries.flatMap { it.roles + it.works } + Units.ALL) assertTrue(e, e in com.vstechlabs.crewroof.ui.WORDS) }

    // ---- the phone's own camera, lock and folder

    @Test fun cameraForABill() {
        fill(Sample.shop()); start(); tap("Sites"); tap("Joseph · Gate"); tap("+ Material or cost"); type("Amount", "10"); tap("Add a photo of the bill"); paint("38-camera"); tap("Take a photo")
        val asked = shadowOf(activity).nextStartedActivityForResult.intent; assertEquals(android.provider.MediaStore.ACTION_IMAGE_CAPTURE, asked.action); @Suppress("DEPRECATION") val to = asked.getParcelableExtra<Uri>(android.provider.MediaStore.EXTRA_OUTPUT)!!
        app.contentResolver.openOutputStream(to)!!.use { it.write(jpeg(0xFF557799.toInt())) }; shadowOf(activity).receiveResult(asked, Activity.RESULT_OK, null); see("Other photo"); tap("Save"); assertTrue(Pictures.file(app, shop.spends.last().file).exists())
    }

    @Test fun lockKeepsEverythingShut() {
        val guard = shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)); fill(Sample.shop()); start(); icon("Settings"); tap("App lock"); assertFalse("the phone has no lock", app.prefs.settings.value.lock)
        guard.setIsDeviceSecure(true); tap("App lock"); assertTrue(app.prefs.settings.value.lock); see("Records"); scenario!!.close(); app.lock.leave(); org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofMinutes(2)); app.lock.back()
        start(); see("CrewRoof is locked"); assertTrue(nodes("Today").fetchSemanticsNodes().isEmpty()); paint("39-locked", colours = 2)
        app.lock.unlock(); see("Today"); app.prefs.update { it.copy(lock = false) }
        var t = 0L; val l = com.vstechlabs.crewroof.data.Lock { t }; assertFalse(l.open.value); l.unlock(); t = 1000; l.leave(); t = 50_000; l.back(); assertTrue("a minute away is fine", l.open.value); l.leave(); t = 120_000; l.back(); assertFalse(l.open.value); l.back()
    }

    @Test fun automaticBackup() = runBlocking {
        val tree = FakeFolder.make(); val file = Pictures.add(app, picked("a", jpeg(0xFF8899AA.toInt())))!!; fill(Sample.shop(listOf(Photo(file, Work.GATE, "Sliding", 1)))); val before = shop
        File(FakeFolder.dir, "mine.txt").writeText("x"); for (d in 1..4) File(FakeFolder.dir, "crewroof-auto-2026-01-0$d.zip").writeText("old")
        val on = AutoBackup.start(app, tree); assertTrue(org.robolectric.shadows.ShadowLog.getLogsForTag("CrewRoof").joinToString { it.throwable?.stackTraceToString()?.take(900).orEmpty().replace("\n", " ") }, on); val auto = AutoNames.name(LocalDate.now())
        assertEquals(setOf("mine.txt", "crewroof-photos", auto, "crewroof-auto-2026-01-04.zip", "crewroof-auto-2026-01-03.zip"), FakeFolder.dir.list()!!.toSet()); assertEquals(listOf(file), File(FakeFolder.dir, "crewroof-photos").list()!!.toList())
        File(FakeFolder.dir, "crewroof-photos/$file").writeText("cut short"); assertTrue(AutoBackup.start(app, tree)); assertEquals(Pictures.file(app, file).length(), File(FakeFolder.dir, "crewroof-photos/$file").length())
        // As on a new phone: nothing there but the folder.
        fill(Shop()); Pictures.delete(app, listOf(file)); assertTrue(AutoBackup.start(app, tree)); assertTrue("empty records replace nothing", File(FakeFolder.dir, auto).length() > 500)
        val found = AutoBackup.open(app, tree)!!; assertEquals(before, found); assertEquals(1, Backup.photosFound(app, found)); assertTrue(Backup.apply(app, found)); assertEquals(before, shop); assertTrue(Pictures.file(app, file).exists())
        FakeFolder.broken = true; assertFalse(AutoBackup.start(app, tree)); assertNull(AutoBackup.open(app, tree)); assertTrue(app.prefs.settings.value.autoFailed); assertEquals(app.prefs.settings.value, Prefs(app).settings.value)
        AutoBackup.stop(app); assertEquals("", app.prefs.settings.value.autoFolder); FakeFolder.dir.deleteRecursively(); Unit
    }

    @Test fun automaticBackupFromSettings() {
        val tree = FakeFolder.make(); fill(Sample.shop()); start(); icon("Settings"); tap("Automatic backup"); see("Google Drive", part = true); tap("Choose folder"); fun answer() = shadowOf(activity).nextStartedActivityForResult.let { shadowOf(activity).receiveResult(it.intent, Activity.RESULT_OK, Intent().setData(tree)) }
        answer(); until("the toast") { ShadowToast.getTextOfLatestToast() == "Automatic backup is on" }; see("On. Last saved", part = true); paint("40-records")
        val before = shop; app.store.update { Shop() }; tap("Restore from the folder"); answer(); see("Replace everything in the app?"); tapLast("Restore"); until("the restore") { shop == before && ShadowToast.getTextOfLatestToast() == "Backup restored" }
        FakeFolder.broken = true; tap("Restore from the folder"); answer(); until("the toast") { ShadowToast.getTextOfLatestToast() == "No CrewRoof copies were found in this folder" }
        tap("Automatic backup"); tap("Stop"); assertEquals("", app.prefs.settings.value.autoFolder)
    }

    // ---- work measured at the end

    @Test fun roofMeasuredAtTheEnd() {
        fill(Sample.shop()); start(); tap("Sites"); icon("Add a site"); type("Client", "Mary"); type("Place", "Edappally"); tap("Roofing"); tap("By measurement"); paint("43-by-measure"); tap("Save"); see("Some items have no price yet", part = true); see("No price yet")
        tap("Set price"); type("Price for one", "85"); paint("44-rate"); tap("Save"); see("₹85 per sq ft"); tap("Measure"); see("Nothing measured yet", part = true); tap("+ Add a part")
        nodes("Save").onFirst().assertIsNotEnabled(); type("Name of the part (optional)", "Front slope"); type("Length, ft", "24"); rule.onAllNodes(hasSetTextAction() and hasText("inches")).onFirst().performTextReplacement("14"); idle(); type("Width, ft", "14"); see("Below 12"); nodes("Save").onFirst().assertIsNotEnabled()
        rule.onAllNodes(hasSetTextAction() and hasText("inches")).onFirst().performTextReplacement("6"); idle(); see("343 sq ft"); paint("45-part"); tap("Save, next one"); type("Length, ft", "24"); type("Width, ft", "12"); type("How many of this size", "2"); tap("Save"); see("919 sq ft")
        tap("+ Add a part"); tap("Take off"); type("Length, ft", "4"); type("Width, ft", "3"); tap("Save"); see("907 sq ft"); see("₹77,095"); paint("46-measured"); tap("Part 2"); type("How many of this size", ""); tap("Save"); see("619 sq ft"); tap("Taken off 3"); tap("Remove"); see("631 sq ft"); icon("Back")
        see("Price by measurement"); assertEquals(53635_00L, Office.price(shop, shop.sites.last())); paint("47-measured-site"); icon("Edit"); type("Client's phone (optional)", "0000000000"); tap("Save"); tap("Tell the client")
        assertEquals("Hello Mary, the work is measured:\nRoofing: 631 sq ft × ₹85 = ₹53,635\nPrice by measurement: ₹53,635\nSample Engineering Works, 00000 00000", shadowOf(activity).nextStartedActivity.data!!.getQueryParameter("text"))
        tap("PDF"); until("the toast") { ShadowToast.getTextOfLatestToast() == "It could not be shared" }; for (lang in listOf("en", "ml")) keep(SheetPaint.bitmap(PaperText.measured(SlipText.inLanguage(app, lang), shop, shop.sites.last(), Sample.today, 53635_00)), "48-sheet-$lang")
        tap("+ Add an item"); type("What is it for?", "Transport"); tap("Fixed price"); type("Amount", "1500"); tap("Save"); assertEquals(55135_00L, Office.price(shop, shop.sites.last())); tap("+ Add an item"); type("What is it for?", "Truss"); tap("kg"); type("Price for one", "120"); tap("Save"); see("Some items still need a price or measuring")
        tap("Measure"); tap("+ Add a part"); type("How much", "40.5x"); see("40.5 kg"); tap("Save"); icon("Edit"); tap("running ft"); see("Another unit clears what was measured"); tap("Save"); see("Nothing measured yet", part = true); icon("Edit"); tap("Delete"); tapLast("Delete"); see("Price by measurement")
        tap("Transport"); type("Amount", "2000"); tap("Save"); assertEquals(55635_00L, Office.price(shop, shop.sites.last())); tap("Make a bill"); see("Total"); assertEquals(55635_00L, Office.sum(shop.papers.last()).total)
    }

    @Test fun oneSiteWithSeveralItems() {
        fill(Sample.shop()); start(); tap("Sites"); icon("Add a site"); type("Client", "Mary"); tap("Gate"); tap("Roofing"); tap("Grill"); see("One price for all"); tap("Price per item"); paint("51-several-form"); tap("Save"); see("Mary · Gate, Roofing, Grill"); assertEquals(3, shop.rates.size)
        nodes("Set price").onFirst().go(); type("Amount", "46800"); paint("52-item-fixed"); tap("Save"); see("Some items still need a price or measuring"); nodes("Set price").onFirst().go(); tap("By measurement"); type("Price for one", "85"); tap("Save"); tap("Set price"); type("Amount", "15000"); tap("Save")
        see("Not measured yet", part = true); paint("53-several-site"); icon("Edit"); tap("Roofing"); tap("Railing"); tap("Save"); see("Mary · Gate, Grill, Railing"); assertEquals("what has a price stays", listOf("Gate", "Roofing", "Grill", "Railing"), shop.rates.map { it.name })
        tap("Roofing"); icon("Edit"); tap("Delete"); tapLast("Delete"); tap("Set price"); type("Amount", "1000"); tap("Save"); see("Total"); tap("Tell the client"); val text = shadowOf(activity).nextStartedActivity
        assertNotNull(text); assertEquals("Hello Mary, this is the price of the work:\nGate: ₹46,800\nGrill: ₹15,000\nRailing: ₹1,000\nTotal: ₹62,800\nSample Engineering Works, 00000 00000", measureMessage(app, shop, shop.sites.last(), 62800_00))
        assertEquals("Price" to 3, PaperText.measured(app, shop, shop.sites.last(), Sample.today, 62800_00).let { it.title to it.rows.size }); tap("Make a bill"); assertEquals(listOf("Gate", "Grill", "Railing"), shop.papers.last().items.map { it.name })
        icon("Back"); icon("Edit"); tap("One price for all"); type("Agreed price (optional)", "60000"); tap("Save"); assertFalse(shop.sites.last().measured); icon("Back"); see("Mary · Gate, Grill, Railing"); assertTrue("back to the list, not to the deleted item", rule.onAllNodesWithContentDescription("Add a site").fetchSemanticsNodes().isNotEmpty()); paint("54-several-list")
    }

    @Test fun oneWorkerAtSeveralSites() {
        fill(Sample.shop().let { s -> s.copy(days = s.days.filter { it.date != Sample.t }) }); start(); tap("Suresh"); tap("Several places"); nodes("Save: 0 places").onFirst().assertIsNotEnabled(); tap("Workshop"); tap("Thomas · Car porch"); tap("Joseph · Gate"); tap("Workshop"); paint("55-several-places")
        tap("Save: 2 places"); assertEquals(listOf(Part(6, 240), Part(7, 240)), shop.day(1, Sample.t)!!.parts); see("Suresh · 4 h"); paint("56-shared-day"); tap("Anil"); tap("Several places"); tap("Cancel"); tap("Joseph · Gate"); assertEquals(listOf(Part(7, 480)), shop.day(2, Sample.t)!!.parts)
    }

    /** The lines of the message must add up to the price the client is told. */
    @Test fun messageShowsDiscountAndGst() {
        var s = Office.save(Sample.shop(), Paper(0, PaperKind.QUOTE, 0, "Asha", "", "Roofing", 1, listOf(Item("Roofing", Units.SQFT, "", 0, 85_00)), gst = 18, discount = 500_00)); s = Office.accept(s, s.papers.last().id)
        s = Office.setPart(s, s.rates.last().id, -1, Measure("", "10 x 10", 100_00)); val x = s.sites.last(); val price = Office.price(s, x)!!; assertEquals(8000_00L, price)
        val m = measureMessage(app, s, x, price); assertTrue(m, "= ₹8,500\nDiscount: " + Rupee.text(-500_00) + "\nPrice by measurement: ₹8,000 + GST 18%" in m)
        val p = PaperText.measured(app, s, x, Sample.today, price); assertEquals(listOf("Discount" to Rupee.text(-500_00)), p.sums); assertTrue(p.foot.any { "GST 18%" in it })
    }

    @Test fun quotationMeasuredLater() {
        fill(Sample.shop()); start(); tap("More"); tap("Quotations and bills"); icon("New quotation"); type("Client", "Asha"); tap("Roofing"); tap("Save"); tap("+ Add a line"); type("What is it for?", "Roofing sheet"); tap("Measured at the end"); type("Price for one", "85"); tap("Save"); see("₹85 per sq ft, measured at the end"); paint("49-open-quote")
        val only = PaperText.of(app, shop, shop.papers.last()); assertEquals("After measuring", only.total.second); val both = PaperText.of(app, shop, shop.papers.last().let { it.copy(items = it.items + Item("Gate", Units.LUMP, "", 100, 5000_00)) }); assertTrue(both.foot.any { "not in this total" in it }); keep(SheetPaint.bitmap(both), "50-open-sheet")
        tap("Client agreed: make it a site"); see("Not measured yet", part = true); assertTrue(shop.sites.last().measured); assertEquals("Roofing sheet", shop.rates.single().name)
    }

    // ---- the whole business

    @Test fun duesAndReminder() {
        fill(Sample.shop()); start(); tap("More"); tap("Who owes us"); see("Work still going on"); paint("41-dues"); tap("Remind"); val sent = shadowOf(activity).nextStartedActivity; assertEquals("no number: any app", Intent.ACTION_CHOOSER, sent.action)
        tap("Thomas · Car porch"); icon("Edit"); type("Client's phone (optional)", "00000-00000x"); type("Agreed price (optional)", "185000"); tap("Save"); app.store.update { it.copy(payTo = "sample@upi") }; tap("Remind"); val chat = shadowOf(activity).nextStartedActivity.data!!
        assertEquals("wa.me/910000000000", chat.host + chat.path); assertEquals("Hello Thomas, a balance of ₹1,25,000 is due for the work (Car porch). Thank you.\nPay to: sample@upi\nSample Engineering Works, 00000 00000", chat.getQueryParameter("text"))
        tap("Mark as finished"); icon("Back"); see("To collect now"); app.store.update { it.copy(sites = emptyList()) }; see("Nobody owes anything", part = true)
    }

    @Test fun monthAndWeekSummary() {
        fill(Book.finish(Sample.shop(), 6, true, Sample.t)); start(); tap("More"); tap("Month and week summary"); see("Jobs finished"); paint("42-summary"); tap("Week"); icon("Earlier"); icon("Later"); tap("Thomas · Car porch"); see("Profit so far")
    }

    // ---- tools

    @Test fun toolsFromSiteToSite() {
        fill(Sample.shop()); start(); tap("Tools"); see("Scaffolding was to be returned", part = true); paint("25-tools"); icon("Add a tool"); type("Name of the tool", "Ladder"); type("Rent per day", "50"); paint("26-tool-form"); tap("Save"); val ladder = shop.tools.last(); assertEquals("L-01" to 50_00L, ladder.code to ladder.rent)
        tap("Move tools"); nodes("Move 0").onFirst().assertIsNotEnabled(); tap("Ladder L-01"); tap("Thomas · Car porch"); paint("27-move"); tap("Move 1"); assertEquals(6L, Yard.place(shop, ladder.id))
        tap("Ladder L-01"); see("Where it was"); tapLast("Thomas · Car porch"); see("Rent per day at this site"); type("Rent per day at this site", "0"); tap("First day"); tap("OK"); tap("Save"); assertEquals(0L, Yard.at(shop, ladder.id)!!.rent)
        tapLast("Thomas · Car porch"); tap("It was never there"); tapLast("Remove"); see("Is at"); assertEquals(0L, Yard.place(shop, ladder.id)); icon("Edit"); tap("Hired in"); type("We pay per day", "80"); see("₹80"); tap("Return by"); tap("OK"); tap("Save"); assertTrue(shop.tools.last().let { it.hired && it.cost == 80_00L && it.rent == 0L && it.back == Sample.t })
        tap("Move it"); tap("Joseph · Gate"); tap("Date"); tap("Cancel"); tap("Move 1"); assertEquals(7L, Yard.place(shop, ladder.id)); icon("Edit"); tap("No longer"); tap("Save"); icon("Back"); see("No longer in use")
        icon("Add a tool"); type("Name of the tool", "Mistake"); tap("Save"); tap("Mistake M-01"); icon("Edit"); tap("Delete"); tapLast("Delete"); gone("Mistake M-01")
        app.store.update { Book.finish(it, 6, true, Sample.t) }; see("Welding machine W-01 is still at Thomas", part = true); nodes("Move it").onFirst().go(); tap("Move 1"); assertEquals(0L, Yard.place(shop, shop.tools[0].id))
    }

    // ---- a job from its costs to its bill

    @Test fun rentCanBeIncludedOrNot() {
        fill(Sample.shop()); start(); tap("Sites"); tap("Joseph · Gate"); see("Included. So far ₹2,500"); see("Enter the agreed price", part = true); paint("28-labour-site"); tap("Tool rent on the client's bill"); see("Left out"); assertFalse(shop.site(7)!!.rent)
        tap("Tool rent on the client's bill"); assertTrue(shop.site(7)!!.rent); icon("Edit"); tap("Leave out"); type("Agreed price (optional)", "50000"); tap("Save"); assertEquals(false to 50000_00L, shop.site(7)!!.let { it.rent to it.price })
        icon("Back"); icon("Add a site"); type("Client", "New"); nodes("Save").onFirst().assertIsNotEnabled(); tap("Gate"); tap("Labour only"); tap("Save"); assertTrue("usual for labour only", shop.sites.last().rent); icon("Add a site"); type("Client", "Second"); tap("Grill"); tap("Save"); assertFalse(shop.sites.last().rent)
    }

    @Test fun costsPaymentsAndBill() {
        fill(Sample.shop()); start(); tap("Sites"); tap("Joseph · Gate"); tap("+ Material or cost"); type("What", "Primer"); type("How much (optional)", "2 tins"); type("Amount", "900"); tap("Add a photo of the bill"); tap("Choose from the phone")
        shadowOf(activity).nextStartedActivityForResult.let { shadowOf(activity).receiveResult(it.intent, Activity.RESULT_OK, Intent().setData(picked("bill", jpeg(0xFF99AA88.toInt())))) }; see("Other photo"); paint("29-cost"); tap("Save")
        val x = shop.spends.last(); assertTrue(x.billed && x.amount == 900_00L); assertTrue(Pictures.file(app, x.file).exists()); assertTrue("backups must have it", x.file in shop.files)
        tap("Primer"); tap("Remove"); tap("Transport"); tapLast("Leave out"); tap("Save"); assertEquals(SpendKind.TRANSPORT to "", shop.spends.last().let { it.kind to it.file }); assertFalse(Pictures.file(app, x.file).exists()); tap("Primer"); tap("Delete"); tapLast("Delete"); gone("Primer")
        tap("+ Client payment"); type("Amount", "5000"); type("Note (optional)", "UPI"); tap("Save"); assertEquals(5000_00L, shop.receipts.last().amount)
        tap("Make a bill"); see("A line has no price yet", part = true); tap("Labour"); type("Price for one", "1200"); tap("Save"); gone("A line has no price yet. Tap it to enter one."); val b = shop.papers.last(); assertEquals(PaperKind.BILL, b.kind); assertEquals(listOf("Labour", "Tool rent: Grinder G-01", "Tool rent: Scaffolding", "Lorry"), b.items.map { it.name })
        assertEquals(19.5 * 1200 + 500 + 2000 + 1500, Office.sum(b).total / 100.0, 0.0); paint("30-bill"); keep(SheetPaint.bitmap(PaperText.of(app, shop, b)), "31-bill-sheet"); icon("Back"); see("Profit so far"); see("Balance due"); icon("Remove ₹5,000"); tapLast("Remove"); assertEquals(1, shop.receipts.size); tap("Joseph"); tap("Delete"); tapLast("Delete"); assertTrue(shop.papers.none { it.kind == PaperKind.BILL })
    }

    @Test fun quotationToSite() {
        fill(Sample.shop()); start(); tap("More"); tap("Quotations and bills"); tap("Mary"); see("How the client sees it"); paint("32-quote"); icon("Back"); icon("New quotation"); type("Client", "Asha"); type("Place", "Kochi"); tap("Gate"); tap("Grill"); tap("Save"); see("Quotation Q-0002")
        tap("+ Add a line"); type("What is it for?", "sliding"); tap("Sliding gate, MS 80×40 · ₹650"); type("How much", "10 x 5"); see("= 50 sq ft"); paint("33-line"); tap("Save"); see("10 × 5 = 50 sq ft × ₹650"); tap("+ Add a line"); type("What is it for?", "Fixing"); tap("lump sum"); type("Amount", "2500"); tap("Save")
        tap("+ Add a line"); type("What is it for?", "Paint"); type("Another unit", "litre"); icon("Add: Another unit"); type("How much", "4"); type("Price for one", "300"); tap("Save"); see("4 litre × ₹300"); tap("Paint"); tap("Remove this line"); gone("Paint")
        tap("18%"); type("Discount", "1000"); type("Note (optional)", "Two weeks"); val p = shop.papers.last(); assertEquals(PaperSum(35000_00, 1000_00, 34000_00, 3060_00, 40120_00), Office.sum(p)); assertEquals("Two weeks", p.note)
        tap("Picture"); until("the share sheet") { shadowOf(activity).nextStartedActivity?.action == Intent.ACTION_CHOOSER }; tap("Send PDF"); until("the toast") { ShadowToast.getTextOfLatestToast() == "It could not be shared" }; tap("മലയാളം"); assertEquals("ml", app.prefs.settings.value.paperLanguage)
        icon("Edit"); type("Place", "Aluva"); tap("Save"); tap("Client agreed: make it a site"); see("Profit so far"); assertEquals("Asha" to 34000_00L, shop.sites.last().let { it.client to it.price }); assertEquals(shop.sites.last().id, shop.paper(p.id)!!.site); icon("Back"); tap("Open the site"); see("Aluva")
    }

    @Test fun defaultsAndParts() {
        fill(Sample.shop()); start(); icon("Settings"); tap("Tools, quotations and bills"); paint("34-defaults"); type("Percent", "10x"); type("Address", "Main road"); type("GSTIN", "32abc-1"); type("Payment details", "sample@upi"); type("Terms", "50% advance"); tap("Save"); assertEquals(listOf(true, 10L, "Main road", "32ABC1", "sample@upi", "50% advance"), shop.let { listOf(it.marginPercent, it.margin, it.address, it.gstin, it.payTo, it.terms) })
        tap("Tools, quotations and bills"); tap("₹ per day"); type("₹ per day", "25"); tap("Tools and rent"); tapLast("Quotations and bills"); assertFalse(shop.useTools || shop.usePapers); tap("Save"); icon("Back"); tap("Gallery"); see("Add photos of finished work", part = true); tap("More"); gone("Quotations and bills"); see("Workers"); assertEquals("nothing is deleted", 3 to 1, shop.tools.size to shop.papers.size)
    }

    /** Long quotations go on several pages, and nothing is lost or cut on the way. */
    @Test fun sheetsInBothLanguages() {
        val s = Sample.shop().copy(address = "Main road, Aluva", gstin = "32SAMPLE", payTo = "sample@upi", terms = "50% advance"); val p = s.papers.last()
        for (lang in listOf("en", "ml")) { val t = PaperText.of(SlipText.inLanguage(app, lang), s, p.copy(discount = 1000_00)); assertTrue(t.describe().contains("Q-0001")); keep(SheetPaint.bitmap(t), "35-quote-$lang") }
        fun ink(b: Bitmap) = IntArray(1000 * 1440).also { b.getPixels(it, 0, 1000, 40, 10, 1000, 1440) }.count { it != -1 }
        // Found in 0.2.0: with some numbers of lines the last page was empty.
        for (n in 1..45) { val made = ArrayList<Bitmap>(); SheetPaint.paginate(PaperText.of(app, s, p.copy(items = List(n) { p.items[it % 4] })), { Bitmap.createBitmap(SheetPaint.WIDTH, SheetPaint.PAGE, Bitmap.Config.ARGB_8888).also { b -> made += b }.let(::Canvas).apply { drawColor(-1) } }) { }; made.forEachIndexed { i, b -> assertTrue("$n lines, page ${i + 1} of ${made.size} is empty", ink(b) > 10); b.recycle() } }
        val long = PaperText.of(app, s, p.copy(items = List(40) { p.items[it % 4] })); val pages = ArrayList<Bitmap>()
        SheetPaint.paginate(long, { Bitmap.createBitmap(SheetPaint.WIDTH, SheetPaint.PAGE, Bitmap.Config.ARGB_8888).also { b -> pages += b }.let(::Canvas).apply { drawColor(-1) } }) { }; assertTrue("${pages.size} pages", pages.size in 3..5); keep(pages[0], "36-page-1"); keep(pages.last(), "37-page-last")
        runCatching { SheetPaint.pdf(long, ByteArrayOutputStream()) }
    }

    // ---- photos

    @Test fun galleryFromPickToShare() {
        app.store.update { Book.setTrade(it.copy(name = "Sample Works", phone = "000"), Trade.WELDING) }; start(); tap("More"); tap("Gallery"); see("Add photos of finished work", part = true); icon("Add photos"); tap("Choose from the phone")
        val asked = shadowOf(activity).nextStartedActivityForResult
        val uris = listOf(picked("a", jpeg(0xFF8899AA.toInt())), picked("b", jpeg(0xFFAA8866.toInt(), 3000, 1500)), picked("broken", ByteArray(9)))
        val data = Intent().apply { clipData = android.content.ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } } }
        shadowOf(activity).receiveResult(asked.intent, Activity.RESULT_OK, data); idle()
        see("Add photos: 3"); tap("Railing"); type("What it shows (optional)", "SS railing"); tap("Save"); until("both photos") { shop.photos.size == 2 }; see("SS railing"); until("the toast") { ShadowToast.getTextOfLatestToast() == "Photos that could not be added: 1" }
        val wide = shop.photos[1].let { BitmapFactory.decodeFile(Pictures.file(app, it.file).path) }; assertEquals("made smaller", 2048 to 1024, wide.width to wide.height)
        type("Search", "gate"); see("Nothing found"); type("Search", "ss"); tap("Railing 2"); icon("Choose SS railing"); see("Share 1"); tapLast("SS railing"); tap("Share ", part = true); until("the share sheet") { shadowOf(activity).nextStartedActivity?.action == Intent.ACTION_CHOOSER }; paint("14-gallery")
        val sent = BitmapFactory.decodeFile(File(app.cacheDir, "share/work-1.jpg").path); assertTrue("the shop's name is under the photo", sent.height > 1024 && sent.height != 1200); keep(sent, "15-shared")
        tap("Business name and number under the photos"); assertFalse(app.prefs.settings.value.stamp); icon("Cancel")
        tap("SS railing"); icon("Edit"); type("What it shows (optional)", "Steel railing"); tap("Gate"); tap("Save"); see("Steel railing"); icon("Back"); type("Search", ""); tap("All"); icon("Choose Steel railing"); icon("Delete"); tapLast("Delete"); until("one left") { shop.photos.size == 1 }; assertEquals(1, Pictures.dir(app).listFiles()!!.size)
    }

    // ---- records

    @Test fun recordsAreStillThereAfterClosing() {
        fill(Sample.shop()); assertEquals(shop, Store(app).shop.value); app.prefs.update { it.copy(dark = "DARK", language = "ml", stamp = false, backup = 7) }; assertEquals(app.prefs.settings.value, Prefs(app).settings.value)
    }

    @Test fun damagedRecordsAreKeptAndReported() {
        File(app.filesDir, "shop.txt").writeText("CREWROOF\t1\nS\tcut"); app.store = Store(app); assertTrue(app.store.damaged); start(); see("could not be read", part = true); assertTrue(app.filesDir.list()!!.any { it.startsWith("shop-damaged") }); tap("Settings"); see("Records")
    }

    @Test fun fullPhoneIsReported() {
        app.store.shop; File(app.filesDir, "shop.txt.new").mkdirs(); File(app.filesDir, "shop.txt.new/x").writeText("x"); app.store.update { it.copy(name = "A") }; app.store.settle()
        if (app.store.failed.value) { start(); see("could not be saved", part = true); File(app.filesDir, "shop.txt.new").deleteRecursively(); tap("Try again"); app.store.settle(); assertFalse(app.store.failed.value) }
        assertEquals("A", shop.name)
    }

    @Test fun backupAndRestore() = runBlocking {
        val file = Pictures.add(app, picked("a", jpeg(0xFF8899AA.toInt())))!!
        fill(Sample.shop(listOf(Photo(file, Work.GATE, "Sliding", 1)))); val before = shop
        val zip = ByteArrayOutputStream(); val to = Uri.parse("content://files/b.zip"); shadowOf(app.contentResolver).registerOutputStream(to, zip)
        assertTrue(Backup.save(app, to)); assertTrue(app.prefs.settings.value.backup > 0)
        val other = Pictures.add(app, picked("c", jpeg(0)))!!; fill(Shop(name = "Other", photos = listOf(Photo(other, Work.GRILL, "", 1)))); Pictures.delete(app, listOf(file))
        val from = picked("b.zip", zip.toByteArray()); val found = Backup.open(app, from); assertEquals(before, found); assertEquals("nothing changed yet", "Other", shop.name)
        assertTrue(Backup.apply(app, found!!)); assertEquals(before, shop); assertEquals(listOf(file), Pictures.dir(app).list()!!.toList()); assertEquals(before, Store(app).shop.value)
        for (n in listOf(0, 10, zip.size() / 2)) assertNull("cut at $n", Backup.open(app, picked("cut$n", zip.toByteArray().copyOf(n))))
        val bad = ByteArrayOutputStream(); java.util.zip.ZipOutputStream(bad).use { z -> for ((n, c) in listOf("photos/../../evil.jpg" to "x", "records.txt" to Codec.encode(Shop()))) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(c.toByteArray()) } }
        assertEquals(Shop(), Backup.open(app, picked("bad", bad.toByteArray()))); assertFalse(File(app.cacheDir, "evil.jpg").exists() || File(app.filesDir, "evil.jpg").exists())
        Unit
    }

    @Test fun restoreFromSettings() {
        fill(Sample.shop()); val zip = ByteArrayOutputStream(); val to = Uri.parse("content://files/b.zip"); shadowOf(app.contentResolver).registerOutputStream(to, zip)
        start(); icon("Settings"); paint("16-settings"); tap("Back up"); shadowOf(activity).nextStartedActivityForResult.let { shadowOf(activity).receiveResult(it.intent, Activity.RESULT_OK, Intent().setData(to)) }; until("the toast") { ShadowToast.getTextOfLatestToast() == "Backup saved" }
        val before = shop; app.store.update { Shop() }
        tap("Restore"); shadowOf(activity).nextStartedActivityForResult.let { shadowOf(activity).receiveResult(it.intent, Activity.RESULT_OK, Intent().setData(picked("bad", ByteArray(4)))) }; until("the toast") { ShadowToast.getTextOfLatestToast() == "This isn't a complete CrewRoof backup" }
        tap("Restore"); shadowOf(activity).nextStartedActivityForResult.let { shadowOf(activity).receiveResult(it.intent, Activity.RESULT_OK, Intent().setData(picked("b", zip.toByteArray()))) }; see("Replace everything in the app?"); see("Workers: 5", part = true); tapLast("Restore"); until("the restore") { shop == before && ShadowToast.getTextOfLatestToast() == "Backup restored" }
        tap("History of changes"); see("Anil · ", part = true); paint("17-history"); icon("Back"); tap("Fri"); assertEquals(java.time.DayOfWeek.FRIDAY, shop.payDay); icon("Less: A full day is"); assertEquals(450, shop.full)
        for (t in listOf("Tips and features", "What's new", "Is my data safe?", "Open source licences")) { tap(t); see("Close"); tap("Close") }
        tap("Contact"); assertTrue(shadowOf(activity).nextStartedActivity.dataString!!.startsWith("mailto:vstechlabs.apps@gmail.com")); tap("Check for updates"); tap("Open Google Play"); assertEquals("market://details?id=${app.packageName}", shadowOf(activity).nextStartedActivity.dataString)
        for (p in Palette.entries.map { it.name[0] + it.name.drop(1).lowercase() } + "Phone") tap(p); assertEquals(PHONE, app.prefs.settings.value.theme); tap("Dark"); tap("മലയാളം"); assertEquals("ml", app.prefs.settings.value.language)
    }

    // ---- the payslip

    @Test fun payslipInBothLanguages() {
        val s = Sample.shop(); val week = Week.of(Sample.today, s.payDay)
        for (lang in listOf("en", "ml")) for (w in listOf(2L, 4L)) {
            val t = SlipText.of(SlipText.inLanguage(app, lang), s, Pay.slip(s, s.worker(w)!!, week)); assertEquals(if (lang == "en") "Payslip" else "ശമ്പള സ്ലിപ്പ്", t.title); assertTrue(t.describe().contains("₹"))
            keep(SlipPaint.bitmap(t), "18-slip-$lang-$w"); val pdf = ByteArrayOutputStream(); runCatching { SlipPaint.pdf(t, pdf) }
        }
    }

    // ---- everything that can be pressed

    @Test fun pressEverything() { fill(Sample.shop()); Walk(rule) { launch() }.use { w -> val n = w.run(900); println("Pressed $n different things; forms: ${w.forms}"); assertTrue("only $n: ${w.path.takeLast(20)}", n > 120) } }

    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPhoneLargeTextMalayalam() { RuntimeEnvironment.setFontScale(1.4f); fill(Sample.shop()); app.prefs.update { it.copy(language = "ml", dark = "DARK") }; Walk(rule) { launch() }.use { assertTrue(it.run(250) > 60) } }

    @Test @Config(qualifiers = "w360dp-h740dp") fun malayalamPictures() {
        fill(Sample.shop()); app.prefs.update { it.copy(language = "ml") }; start(); paint("20-ml-today")
        for ((i, t) in listOf("ശമ്പളം", "സൈറ്റുകൾ", "ടൂളുകൾ").withIndex()) { tapLast(t); paint("2${i + 1}-ml") }
    }

    // ---- starting

    @Test fun whatsNewAndCrashReport() {
        assertTrue(WhatsNew.since(0).isEmpty()); assertEquals(WhatsNew.HISTORY.size, WhatsNew.since(-1).size); assertEquals(WhatsNew.HISTORY.map { it.code }.sortedDescending(), WhatsNew.HISTORY.map { it.code }); assertEquals(BuildConfig.VERSION_CODE, WhatsNew.HISTORY[0].code)
        app.prefs.whatsNewSeen = -1; start(); see(WhatsNew.HISTORY[0].name); tap("OK"); scenario!!.close()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        try { Thread.setDefaultUncaughtExceptionHandler { _, _ -> }; CrashLog.install(app); Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), IllegalStateException("boom")) } finally { Thread.setDefaultUncaughtExceptionHandler(before) }
        assertTrue("boom" in CrashLog.read(app)!!); start(); see("CrewRoof stopped last time"); tap("Copy details"); assertNull(CrashLog.read(app))
    }
}
