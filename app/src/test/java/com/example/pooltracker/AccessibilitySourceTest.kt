package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.w3c.dom.Element
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Source checks that keep the app usable with TalkBack and big fingers, and keep
 * dialogs open when the phone is turned. Like StringResourcesTest, a pragmatic
 * read of the Kotlin sources rather than a lint rule.
 */
class AccessibilitySourceTest {

    private val srcDir: File = listOf("src/main", "app/src/main")
        .map { File(it) }
        .firstOrNull { File(it, "java").isDirectory }
        ?: error("Run from the project or app directory: can't find src/main")
    private val kotlinFiles = File(srcDir, "java").walkTopDown().filter { it.extension == "kt" }.toList()

    @Test
    fun tappableRowsAreAtLeast48dpTall() {
        // A `heightIn(min = N.dp)` that sets up something tappable must give it 48dp.
        val minHeight = Regex("""heightIn\(min = (\d+)\.dp\)""")
        val tappable = Regex("""\.(clickable|selectable|toggleable)\b""")
        val offenders = mutableListOf<String>()
        for (file in kotlinFiles) {
            val lines = file.readLines()
            lines.forEachIndexed { i, line ->
                val m = minHeight.find(line) ?: return@forEachIndexed
                val dp = m.groupValues[1].toInt()
                val chain = lines.subList(i, minOf(lines.size, i + 4)).joinToString("\n")
                if (dp < 48 && tappable.containsMatchIn(chain)) offenders += "${file.name}:${i + 1}  ${line.trim()}"
            }
        }
        assertTrue("Touch targets under 48dp:\n  " + offenders.joinToString("\n  "), offenders.isEmpty())
    }

    @Test
    fun everyDialogAndMenuStandsOffTheCardsBehindIt() {
        // Material 1.3 draws both in the cards' own colour unless they ask for the tint (Theme.kt).
        val bare = mutableListOf<String>()
        var seen = 0
        for (file in kotlinFiles) {
            val lines = file.readLines()
            lines.forEachIndexed { i, line ->
                val tint = when {
                    Regex("""\bAlertDialog\($""").containsMatchIn(line) -> "tonalElevation = DialogTint"
                    Regex("""\bDropdownMenu\(""").containsMatchIn(line) -> "tonalElevation = MenuTint"
                    else -> return@forEachIndexed
                }
                seen++
                if (tint !in lines.subList(i, minOf(lines.size, i + 8)).joinToString("\n")) bare += "${file.name}:${i + 1}"
            }
        }
        assertTrue("Only $seen dialogs and menus found", seen >= 29)
        assertTrue("Without the tint:\n  " + bare.joinToString("\n  "), bare.isEmpty())
    }

    @Test
    fun menusUseAComposeThatHearsBackOnAndroid16() {
        // Before Compose 1.7, Back did nothing on an open menu once the app targeted Android 16.
        val gradle = listOf("build.gradle.kts", "app/build.gradle.kts").map { File(it) }.first { it.exists() && "compose-bom" in it.readText() }.readText()
        val bom = Regex("""compose-bom:(\d{4})\.(\d{2})""").find(gradle)!!
        assertTrue("compose-bom ${bom.value} is too old", bom.groupValues[1].toInt() * 100 + bom.groupValues[2].toInt() >= 202409)
    }

    @Test
    fun openDialogsSurviveTurningThePhone() {
        // `var showX by remember { mutableStateOf(false) }` loses the dialog on rotation;
        // use rememberSaveable (menus that close on rotation anyway are fine).
        val lost = Regex("""var (show\w+) by remember \{""")
        val offenders = kotlinFiles.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line ->
                lost.find(line)?.let { "${file.name}:${i + 1}  ${it.groupValues[1]}" }
            }
        }
        assertTrue("Use rememberSaveable for:\n  " + offenders.joinToString("\n  "), offenders.isEmpty())
    }

    @Test
    fun everyTeamColorHasASpokenName() {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(srcDir, "res/values/strings.xml"))
        val arrays = doc.getElementsByTagName("string-array")
        val names = (0 until arrays.length).map { arrays.item(it) as Element }
            .first { it.getAttribute("name") == "team_color_names" }
            .getElementsByTagName("item")
        assertEquals(TeamColorArgbs.size, names.length)
        for (i in 0 until names.length) assertTrue(names.item(i).textContent.isNotBlank())
    }

    @Test
    fun theLastCardScrollsClearOfTheAddButton() {
        // Found by the app testers on a real phone: the round + button stood over "History (11)".
        assertTrue("the button is 56dp tall and 16dp from the edge", AddButtonRoom.value >= 56 + 16)
        val withButton = kotlinFiles.filter { "FloatingActionButton(" in it.readText() }
        assertEquals("a new round button needs room under its list too", listOf("MainActivity.kt"), withButton.map { it.name })
        val list = withButton.single().readText().substringAfter("floatingActionButton = {").substringAfter("contentPadding = PaddingValues(").substringBefore("verticalArrangement")
        assertTrue(list, "bottom = padding.calculateBottomPadding() + AddButtonRoom" in list)
    }

    @Test
    fun theTouchTargetCheckCatchesWhatItShould() {
        val minHeight = Regex("""heightIn\(min = (\d+)\.dp\)""")
        assertEquals("40", minHeight.find(".heightIn(min = 40.dp)")!!.groupValues[1])
    }
}
