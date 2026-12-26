package com.vstechlabs.crewroof

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** One test for each kind of bug found in this app or its sisters. Add to it whenever one is reported. */
class RepeatedBugsTest {
    private val main = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private val screens = File(main, "java/com/vstechlabs/crewroof/ui").listFiles()!!.filter { it.extension == "kt" }

    /** Nett: a date asked for once went on showing yesterday after midnight. */
    @Test fun onlyOnePlaceInTheScreensAsksTheClock() = assertEquals("use currentDay() instead", emptyList<String>(), screens.filter { it.name != "Common.kt" && "LocalDate.now()" in it.readText() }.map { it.name })

    @Test fun textFieldsAreOnlyMadeInOnePlace() = assertEquals(listOf("Common.kt"), screens.filter { "OutlinedTextField(" in it.readText() }.map { it.name })

    /** Nett b15 crashed: a layout that is put together while measuring can't be asked for its natural size, as dialogs and bars do. */
    @Test fun noLayoutThatCrashesInsideDialogs() = assertEquals(emptyList<String>(), screens.filter { Regex("BoxWithConstraints\\s*\\(|SubcomposeLayout").containsMatchIn(it.readText()) }.map { it.name })

    /** Both languages must have the same texts with the same blanks to fill, or the app crashes or shows English in one of them. */
    @Test fun noTextIsThereTwice() { for (d in listOf("values", "values-ml")) Regex("<string name=\"(\\w+)\"").findAll(File(main, "res/$d/strings.xml").readText()).map { it.groupValues[1] }.toList().let { assertEquals(it.toSet().size, it.size) } }

    @Test fun bothLanguagesMatch() {
        fun text(dir: String) = File(main, "res/$dir/strings.xml").readText()
        fun read(dir: String) = Regex("<string name=\"(\\w+)\"[^>]*>(.*)</string>").findAll(text(dir)).associate { it.groupValues[1] to Regex("%\\d\\\$[sd]").findAll(it.groupValues[2]).map { m -> m.value }.toSortedSet().toString() }
        fun lists(dir: String) = Regex("<string-array name=\"(\\w+)\">(.*?)</string-array>", RegexOption.DOT_MATCHES_ALL).findAll(text(dir)).associate { it.groupValues[1] to Regex("<item>").findAll(it.groupValues[2]).count() }
        assertEquals(read("values"), read("values-ml")); assertEquals(lists("values"), lists("values-ml"))
        for (d in listOf("values", "values-ml")) assertTrue("stars come in pairs", text(d).lines().all { l -> l.count { it == '*' } % 2 == 0 })
    }

    /** The app promises to ask for nothing. */
    @Test fun noPermission() = assertFalse("uses-permission" in File(main, "AndroidManifest.xml").readText())
}
