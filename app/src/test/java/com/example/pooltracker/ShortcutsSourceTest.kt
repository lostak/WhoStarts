package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source checks that every dialog, form and list gets the keyboard shortcuts and
 * fixed row heights, in the style of AccessibilitySourceTest: a pragmatic read
 * of the Kotlin views. What the shortcuts and heights do is tested in
 * KeyboardTest and RowHeightsTest; this makes sure nothing is left out.
 */
class ShortcutsSourceTest {

    private val srcDir: File = listOf("src/main", "app/src/main")
        .map { File(it) }
        .firstOrNull { File(it, "java").isDirectory }
        ?: error("Run from the project or app directory: can't find src/main")
    private val sources: Map<String, String> = File(srcDir, "java").walkTopDown()
        .filter { it.extension == "kt" }
        .associate { it.name to it.readText() }

    /** The text from [open] (a '(' or '{') to its matching close, inclusive. */
    private fun balanced(src: String, open: Int): String {
        val close = if (src[open] == '(') ')' else '}'
        var depth = 0
        for (i in open until src.length) {
            if (src[i] == src[open]) depth++
            if (src[i] == close && --depth == 0) return src.substring(open, i + 1)
        }
        error("Unbalanced ${src[open]} at $open")
    }

    private fun lineOf(src: String, index: Int) = src.substring(0, index).count { it == '\n' } + 1

    /** Each `name(` call in the sources: file, line, and its argument list. */
    private fun calls(name: Regex): List<Triple<String, Int, String>> = sources.flatMap { (file, src) ->
        name.findAll(src).map { m -> Triple(file, lineOf(src, m.range.first), balanced(src, m.range.last)) }.toList()
    }

    // ---- the app stays as it is when the phone around it changes ----

    /** Without the whole list, a new mobile network, a Bluetooth keyboard or a fold starts the screen over. */
    @Test fun theAppIsNotRestartedWhenThePhoneChanges() {
        val manifest = File(srcDir, "AndroidManifest.xml").readText()
        val main = Regex("""<activity\s[^>]*android:name="\.MainActivity"[^>]*>""").find(manifest)?.value ?: error("no MainActivity")
        val handled = Regex("""android:configChanges="([^"]*)"""").find(main)?.groupValues?.get(1).orEmpty().split("|").toSet()
        val wanted = "mcc|mnc|touchscreen|keyboard|keyboardHidden|navigation|orientation|screenLayout|uiMode|screenSize|smallestScreenSize|colorMode"
        assertEquals(wanted.split("|").toSet(), handled)
    }

    // ---- a tap does what the screen shows now ----

    /**
     * pointerInput(Unit) starts its listener once, with the callbacks of that moment. The winner tile called its first one
     * for good: after one game, tapping a name did nothing (found on a real Android phone image, Dec 26 2026).
     * Such a callback goes through rememberUpdatedState.
     */
    @Test fun aTapListenerNeverHoldsAnOldCallback() {
        val stale = sources.flatMap { (file, src) ->
            Regex("""\.pointerInput\(Unit\) \{""").findAll(src).flatMap { m ->
                val body = balanced(src, m.range.last)
                Regex("""\b(on[A-Z]\w*)\(""").findAll(body).map { "$file:${lineOf(src, m.range.first)} ${it.groupValues[1]}" }
            }.toList()
        }
        assertTrue("Old callbacks in tap listeners:\n  " + stale.joinToString("\n  "), stale.isEmpty())
        val tile = sources.getValue("MainActivity.kt").substringAfter("fun TeamSegment(").substringBefore("\n}\n")
        assertTrue("the winner tile asks for its tap as it is now", "val tapNow by rememberUpdatedState(onTap)" in tile && "offset -> tapNow(offset" in tile)
    }

    // ---- a form's button never does nothing ----

    /** "Add" in New matchup did nothing with a team still empty and scrolled away (app testers, Dec 25 2026). */
    @Test fun aFormThatCannotBeSavedSaysWhy() {
        val submits = Regex("""val (\w+): \(\) -> Unit = \{ if \((.*)\}""")
        val silent = sources.flatMap { (file, src) ->
            submits.findAll(src).filterNot { " else " in it.value || Regex("""onClick = \{? ?${it.groupValues[1]}(\(\) \})?,\s*enabled =""").containsMatchIn(src) }
                .map { "$file:${lineOf(src, it.range.first)} ${it.groupValues[1]}" }.toList()
        }
        assertTrue("Buttons that can be tapped and do nothing:\n  " + silent.joinToString("\n  "), silent.isEmpty())
        val main = sources.getValue("MainActivity.kt")
        assertEquals("New matchup and Matchup settings count a refused tap", 2, Regex("""else refused\+\+""").findAll(main).count())
        assertEquals("and both hand it to the team editor, which names the empty team", 2, Regex("""TeamDraftEditor\([^)]*refused = refused\)""").findAll(main).count())
    }

    // ---- Esc closes every dialog and screen ----

    @Test fun everyDialogClosesOnEsc() {
        // AlertDialog(...) carries it in its modifier; a bare Dialog(...) { } on its content.
        val alerts = calls(Regex("""(?<![\w.])AlertDialog\("""))
        assertTrue("found the app's AlertDialogs", alerts.size >= 15)
        val missing = alerts.filterNot { "closeOnEscape(" in it.third }.map { "${it.first}:${it.second}" }
        assertTrue("AlertDialogs without closeOnEscape:\n  " + missing.joinToString("\n  "), missing.isEmpty())

        val bare = sources.flatMap { (file, src) ->
            Regex("""(?<![\w.])Dialog\(onDismissRequest""").findAll(src).map { m ->
                val args = balanced(src, src.indexOf('(', m.range.first))
                val after = src.indexOf('{', m.range.first + args.length)
                Triple(file, lineOf(src, m.range.first), balanced(src, after))
            }.toList()
        }
        assertEquals("the tiebreaker, tournament and game night screens", 3, bare.size)
        val bareMissing = bare.filterNot { "closeOnEscape(" in it.third }.map { "${it.first}:${it.second}" }
        assertTrue("Dialogs without closeOnEscape:\n  " + bareMissing.joinToString("\n  "), bareMissing.isEmpty())
    }

    @Test fun theWidgetPickerScreenClosesOnEsc() {
        assertTrue(sources.getValue("WidgetConfigActivity.kt").contains("closeOnEscape(onClose = onClose)"))
    }

    // ---- Enter submits every single-line form ----

    @Test fun everySingleLineFieldSubmitsOnEnter() {
        val fields = calls(Regex("""(?<![\w.])(?:Outlined)?TextField\(""")).filter { "singleLine = true" in it.third }
        // Team name and player (add matchup, matchup settings), rename, tournament name and add player,
        // and the add player of a game night and of Killer.
        assertEquals(8, fields.size)
        val missing = fields.filterNot { "submitOnEnter(" in it.third }.map { "${it.first}:${it.second}" }
        assertTrue("Single-line fields without submitOnEnter:\n  " + missing.joinToString("\n  "), missing.isEmpty())
    }

    /** On a real phone (Dec 26 2026) New matchup's Add button lay under the keyboard, and names began with a small letter. */
    @Test fun everyDialogWithNamesToTypeStaysAboveThePhonesKeyboard() {
        val forms = calls(Regex("""(?<![\w.])AlertDialog\(""")).filter { "TextField(" in it.third || "TeamDraftEditor(" in it.third }
        assertEquals("New matchup, Matchup settings, rename, new tournament, game night, Killer, counting points", 7, forms.size)
        val low = forms.filterNot { "Modifier.formDialog()" in it.third && "properties = formDialogProperties()" in it.third }.map { "${it.first}:${it.second}" }
        assertTrue("Forms whose buttons the keyboard covers:\n  " + low.joinToString("\n  "), low.isEmpty())
        val main = sources.getValue("MainActivity.kt")
        assertTrue("safeDrawing holds the keyboard and the bars", main.substringAfter("fun Modifier.formDialog()").substringBefore("@Composable").contains("windowInsetsPadding(WindowInsets.safeDrawing)"))
        val fields = calls(Regex("""(?<![\w.])(?:Outlined)?TextField\(""")).filter { "singleLine = true" in it.third }
        val small = fields.filterNot { "KeyboardType.Number" in it.third || "KeyboardCapitalization.Words" in it.third || "keyboardOptions = nameKeyboard(" in it.third }.map { "${it.first}:${it.second}" }
        assertTrue("Name fields that start with a small letter:\n  " + small.joinToString("\n  "), small.isEmpty())
    }

    /** On a real phone (Dec 27 2026) the game night's result bar had its Undo below the bottom of the screen. */
    @Test fun aDialogThatIsAScreenCoversExactlyTheScreen() {
        val screens = sources.flatMap { (file, src) ->
            Regex("""(?<![\w.])Dialog\(onDismissRequest""").findAll(src).map { m ->
                val args = balanced(src, src.indexOf('(', m.range.first))
                Triple("$file:${lineOf(src, m.range.first)}", args, balanced(src, src.indexOf('{', m.range.first + args.length)))
            }.toList()
        }.filter { "properties" in it.second }
        assertEquals("game night and tournament", 2, screens.size)
        val wrong = screens.filterNot { "properties = screenDialogProperties()" in it.second && ".screenDialog()" in it.third && "windowInsetsPadding(WindowInsets.safeDrawing)" in it.third }.map { it.first }
        assertTrue("Screens Android can push past the bottom:\n  " + wrong.joinToString("\n  "), wrong.isEmpty())
    }

    @Test fun aNewTeamHasABoxForANameFromTheStart() {
        val main = sources.getValue("MainActivity.kt")
        assertEquals("both teams of New matchup and 'Add team'", 3, Regex("""TeamDraft\(initialPlayers = listOf\(""\), initialColor""").findAll(main).count())
    }

    @Test fun nothingElseInterceptsKeysSoCtrlShortcutsReachTheFields() {
        // Only KeyboardViews.kt looks at key events, and it only takes plain Enter and Esc
        // (KeyboardTest), so Compose's own Ctrl+C / X / V / A / Z work in every field.
        val keyHooks = Regex("""\bon(?:Preview)?KeyEvent\b|onInterceptKeyBeforeSoftKeyboard|override fun (?:dispatchKeyEvent|onKeyDown|onKeyUp)""")
        val offenders = sources.filterKeys { it != "KeyboardViews.kt" }
            .flatMap { (file, src) -> keyHooks.findAll(src).map { "$file:${lineOf(src, it.range.first)}" }.toList() }
        assertTrue("Key handling outside KeyboardViews.kt:\n  " + offenders.joinToString("\n  "), offenders.isEmpty())
    }

    @Test fun noTextFieldBlocksTheLongPressMenu() {
        // A field marked read-only or disabled, or with its own pointer handling, would
        // lose the long-press Cut / Copy / Paste / Select all menu.
        val fields = calls(Regex("""(?<![\w.])(?:Outlined)?TextField\("""))
        val blocked = fields.filter { (_, _, args) ->
            "readOnly = true" in args || "enabled = false" in args || "pointerInput" in args || "TextToolbar" in args
        }.map { "${it.first}:${it.second}" }
        assertTrue("Fields that block selection:\n  " + blocked.joinToString("\n  "), blocked.isEmpty())
        assertTrue(sources.values.none { "LocalTextToolbar provides" in it || "LocalTextInputService provides" in it })
    }

    // ---- Fixed row heights ----

    /** Every row given a [RowSpec] height: file, line, spec, and the row's whole call with its content. */
    private fun fixedRows(): List<Triple<String, String, String>> = sources.flatMap { (file, src) ->
        Regex("""\.rowHeight\(RowSpecs\.(\w+)""").findAll(src).map { m ->
            // Back to the Row( / Column( / Card( the modifier belongs to, then its content block.
            val start = Regex("""(?m)^\s*(?:Row|Column|Card)\(\s*$""").findAll(src.substring(0, m.range.first)).last()
            val open = src.indexOf('(', start.range.first)
            val args = balanced(src, open)
            val content = balanced(src, src.indexOf('{', open + args.length))
            Triple("$file:${lineOf(src, m.range.first)}", m.groupValues[1], args + content)
        }.toList()
    }

    @Test fun everyListTypeHasAFixedHeightRow() {
        val used = fixedRows().map { it.second }.toSet()
        assertEquals(
            setOf(
                "leaderboard", "FULL_HISTORY", "ARCHIVE", "TOURNAMENT_LIST", "PLAYER_RECORD", "RIVALRY_RECORD", "TOURNAMENT_PICK", "WIDGET_CHOICE",
                "BADGE", "BADGE_PLAYER", "BADGE_UNLOCK", "NIGHT_STANDING", "NIGHT_TABLE", "NIGHT_PICK", "NIGHT_PAST"
            ),
            used
        )
    }

    @Test fun textInAFixedRowIsOneLineSoItCanNeverGrowTheRow() {
        val offenders = mutableListOf<String>()
        for ((where, spec, block) in fixedRows()) {
            assertTrue("$where has no minimum-height override", "heightIn(min" !in block)
            Regex("""(?<![\w.])Text\(""").findAll(block).forEach { m ->
                val args = balanced(block, m.range.last)
                if ("maxLines = 1" !in args && "maxLines = lines(1)" !in args) offenders += "$where ($spec): Text${args.take(60)}"
            }
        }
        assertTrue("Text without maxLines = 1 in a fixed row:\n  " + offenders.joinToString("\n  "), offenders.isEmpty())
    }

    @Test fun wordsThatCouldBeCutWrapOnATightScreen() {
        // a text that may end in "…" asks lines(1); only numbers and labels that always fit stay at one line
        val cut = fixedRows().flatMap { (where, spec, block) ->
            Regex("""(?<![\w.])Text\(""").findAll(block).map { balanced(block, it.range.last) }
                .filter { "TextOverflow.Ellipsis" in it && "maxLines = lines(1)" !in it }.map { "$where ($spec): Text${it.take(60)}" }
        }
        assertTrue("Text still cut at bigger letters:\n  " + cut.joinToString("\n  "), cut.isEmpty())
        assertTrue("a detail line wraps too", "maxLines = lines(1)" in sources.getValue("MainActivity.kt").substringAfter("fun RowLine(").substringBefore("\n}"))
    }

    @Test fun theLeaderboardSizesEveryRowForTheWholeList() {
        val main = sources.getValue("MainActivity.kt")
        assertTrue(main.contains("val detailLines = leaderboardDetailLines("))
        assertTrue(main.contains("detailLines = detailLines,"))
    }

    @Test fun theChecksFindWhatTheyShould() {
        assertEquals("(a(b)c)", balanced("x(a(b)c)d", 1))
        assertEquals("{ f(1) { } }", balanced("{ f(1) { } } tail", 0))
    }
}
