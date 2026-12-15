package com.example.pooltracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Keeps the app translation-ready: what the screens say lives in
 * res/values/strings.xml, not in the Kotlin views.
 *
 * A pragmatic source check rather than a full lint rule: it reads the Kotlin
 * sources and fails when a Compose `Text("...")` (or a TalkBack label such as
 * `contentDescription = "..."`) is given a string literal with words in it.
 * Literals with no letters ("–", "+", "$score", "${pct}%") are fine, since
 * there's nothing to translate. Use `stringResource(R.string.x)` (or
 * `pluralText(R.plurals.x, n, n)` for counts) instead.
 */
class StringResourcesTest {

    private val srcDir: File = listOf("src/main", "app/src/main")
        .map { File(it) }
        .firstOrNull { File(it, "java").isDirectory }
        ?: error("Run from the project or app directory: can't find src/main")
    private val kotlinFiles = File(srcDir, "java").walkTopDown().filter { it.extension == "kt" }.toList()
    private val stringsXml = File(srcDir, "res/values/strings.xml")

    /** Where a user-facing string literal starts: `Text("`, `contentDescription = "`, ... */
    private val sinks = listOf(
        Regex("""(?<![\w.])Text\(\s*(?:text\s*=\s*)?""""),
        Regex("""\bcontentDescription\s*=\s*""""),
        Regex("""\bonClickLabel\s*=\s*""""),
        Regex("""\bonClick\(\s*label\s*=\s*""""),
        Regex("""\bCustomAccessibilityAction\(\s*""""),
        Regex("""\bshowMessage\(\s*""""),
        Regex("""\bshowSnackbar\(\s*(?:message\s*=\s*)?""""),
    )

    @Test
    fun noHardCodedWordsInComposeText() {
        val offenders = mutableListOf<String>()
        for (file in kotlinFiles) {
            val source = file.readText()
            for (sink in sinks) {
                for (match in sink.findAll(source)) {
                    val quote = match.range.last
                    if (isInComment(source, match.range.first)) continue
                    val literal = readStringLiteral(source, quote) ?: continue
                    if (hasWords(literal)) {
                        val line = source.substring(0, quote).count { it == '\n' } + 1
                        offenders += "${file.name}:$line  \"$literal\""
                    }
                }
            }
        }
        if (offenders.isNotEmpty()) {
            fail(
                "Hard-coded user-facing text; move it to res/values/strings.xml and use " +
                    "stringResource(R.string.x) or pluralText(R.plurals.x, n, n):\n  " +
                    offenders.joinToString("\n  ")
            )
        }
    }

    @Test
    fun theCheckCatchesWhatItShould() {
        // The detector itself: words are caught, templates and symbols aren't.
        assertTrue(hasWords("Cancel"))
        assertTrue(hasWords("\$name won"))
        assertTrue(hasWords("History (\${matchup.history.size})"))
        assertTrue(!hasWords("\${state.scores[0]}"))
        assertTrue(!hasWords("  –  "))
        assertTrue(!hasWords("\$shareA%"))
        assertTrue(!hasWords("\${if (won) \"W\" else \"L\"}"))
        val src = "x Text(\"Hi \${a.b(\"c\")} there\", color = Red)"
        assertEquals("Hi \${a.b(\"c\")} there", readStringLiteral(src, src.indexOf('"')))
        val found = sinks.any { it.containsMatchIn("Text(\n    \"Save\",") }
        assertTrue("multi-line Text( call", found)
        assertTrue("not BasicText", sinks.none { it.containsMatchIn("BasicText(\"x\")") })
    }

    @Test
    fun everyReferencedStringExists() {
        val defined = definedResources()
        val missing = mutableListOf<String>()
        val ref = Regex("""\bR\.(string|plurals)\.(\w+)""")
        for (file in kotlinFiles) {
            for (m in ref.findAll(file.readText())) {
                val (type, name) = m.destructured
                if ("$type/$name" !in defined) missing += "${file.name}: R.$type.$name"
            }
        }
        // The flavours add app_name with resValue in build.gradle.kts.
        missing.removeAll { it.endsWith("R.string.app_name") }
        assertTrue("Not in strings.xml:\n  " + missing.distinct().joinToString("\n  "), missing.isEmpty())
    }

    @Test
    fun stringsXmlIsValidForAapt() {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stringsXml)
        val problems = mutableListOf<String>()
        val names = mutableSetOf<String>()
        fun check(name: String, raw: String) {
            val text = raw.trim()
            val quoted = text.length >= 2 && text.startsWith("\"") && text.endsWith("\"")
            val body = if (quoted) text.substring(1, text.length - 1) else text
            // aapt rejects a bare apostrophe outside double quotes.
            if (!quoted && Regex("""(?<!\\)'""").containsMatchIn(body)) problems += "$name: unescaped apostrophe"
            // Several arguments must be numbered (%1${'$'}s, %2${'$'}d) so translators can reorder them.
            val args = Regex("""%(?!%)(\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdfx]""").findAll(body.replace("%%", "")).toList()
            if (args.size > 1 && args.any { it.groupValues[1].isEmpty() }) problems += "$name: number the format arguments"
            // A lone % in a formatted string must be written %%.
            if (args.isNotEmpty() && Regex("""%(?![\d%]|[sd])""").containsMatchIn(body.replace("%%", ""))) {
                problems += "$name: write a literal % as %%"
            }
        }
        val strings = doc.getElementsByTagName("string")
        for (i in 0 until strings.length) {
            val e = strings.item(i) as Element
            val name = e.getAttribute("name")
            if (!names.add("string/$name")) problems += "$name: defined twice"
            check(name, e.textContent)
        }
        val plurals = doc.getElementsByTagName("plurals")
        for (i in 0 until plurals.length) {
            val e = plurals.item(i) as Element
            val name = e.getAttribute("name")
            if (!names.add("plurals/$name")) problems += "$name: defined twice"
            val items = e.getElementsByTagName("item")
            val quantities = (0 until items.length).map { (items.item(it) as Element).getAttribute("quantity") }
            if ("other" !in quantities) problems += "$name: plurals need an \"other\" item"
            for (j in 0 until items.length) check("$name[${quantities[j]}]", items.item(j).textContent)
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private fun definedResources(): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stringsXml)
        val out = mutableSetOf<String>()
        for (tag in listOf("string", "plurals")) {
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) out += "$tag/" + (nodes.item(i) as Element).getAttribute("name")
        }
        return out
    }

    /** Whether a literal has anything to translate once its templates are taken out. */
    private fun hasWords(literal: String): Boolean {
        var s = stripTemplates(literal)
        s = s.replace(Regex("""\\[nt"'\\$]"""), " ").replace(Regex("""\\u[0-9a-fA-F]{4}"""), " ")
        return s.any { it.isLetter() }
    }

    private fun stripTemplates(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) { out.append(c).append(s[i + 1]); i += 2; continue }
            if (c == '$' && i + 1 < s.length && s[i + 1] == '{') {
                var depth = 1
                i += 2
                while (i < s.length && depth > 0) {
                    when (s[i]) { '{' -> depth++; '}' -> depth-- }
                    i++
                }
                continue
            }
            if (c == '$' && i + 1 < s.length && (s[i + 1].isLetter() || s[i + 1] == '_')) {
                i++
                while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++
                continue
            }
            out.append(c)
            i++
        }
        return out.toString()
    }

    /** The body of the string literal whose opening quote is at [quote], templates included. */
    private fun readStringLiteral(source: String, quote: Int): String? {
        if (source.startsWith("\"\"\"", quote)) return null // raw strings aren't UI text here
        var i = quote + 1
        val start = i
        while (i < source.length) {
            when (source[i]) {
                '\\' -> i += 2
                '"' -> return source.substring(start, i)
                '\n' -> return null
                '$' -> if (i + 1 < source.length && source[i + 1] == '{') {
                    // Skip the template, including any strings nested inside it.
                    var depth = 1
                    i += 2
                    while (i < source.length && depth > 0) {
                        when (source[i]) {
                            '{' -> depth++
                            '}' -> depth--
                            '"' -> {
                                i++
                                while (i < source.length && source[i] != '"') i += if (source[i] == '\\') 2 else 1
                            }
                        }
                        i++
                    }
                } else i++
                else -> i++
            }
        }
        return null
    }

    private fun isInComment(source: String, at: Int): Boolean {
        val lineStart = source.lastIndexOf('\n', at - 1) + 1
        val before = source.substring(lineStart, at).trimStart()
        return before.startsWith("//") || before.startsWith("*") || before.startsWith("/*")
    }
}
