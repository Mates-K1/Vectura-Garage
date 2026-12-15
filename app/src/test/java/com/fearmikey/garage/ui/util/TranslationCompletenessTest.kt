package com.fearmikey.garage.ui.util

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Every locale must translate every translatable string, plural and string-array of the default
 * `values/strings*.xml` files, with the same format placeholders. Otherwise users of that language
 * silently see English (or the app crashes on a bad placeholder).
 */
class TranslationCompletenessTest {

    private sealed interface Res {
        data class Str(val text: String, val formatted: Boolean) : Res
        data class Plural(val other: String) : Res
        data class Array(val size: Int) : Res
    }

    private val resDir: File = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }

    private fun load(dir: File): Map<String, Res> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            // Local resource files only; no DTDs or external entities.
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        val out = mutableMapOf<String, Res>()
        dir.listFiles { f -> f.name.startsWith("strings") && f.name.endsWith(".xml") }.orEmpty().forEach { file ->
            val root = factory.newDocumentBuilder().parse(file).documentElement
            val children = root.childNodes
            for (i in 0 until children.length) {
                val el = children.item(i) as? Element ?: continue
                if (el.getAttribute("translatable") == "false") continue
                val name = el.getAttribute("name")
                out[name] = when (el.tagName) {
                    "string" -> Res.Str(el.textContent, el.getAttribute("formatted") != "false")
                    "plurals" -> {
                        val items = el.getElementsByTagName("item")
                        val other = (0 until items.length).map { items.item(it) as Element }
                            .firstOrNull { it.getAttribute("quantity") == "other" }?.textContent.orEmpty()
                        Res.Plural(other)
                    }
                    "string-array" -> Res.Array(el.getElementsByTagName("item").length)
                    else -> continue
                }
            }
        }
        return out
    }

    private val placeholder = Regex("""%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[sdfxXc]""")

    private fun placeholders(text: String): List<String> =
        placeholder.findAll(text.replace("%%", "")).map { it.value }.sorted().toList()

    @Test
    fun everyLocaleTranslatesEveryDefaultStringWithMatchingPlaceholders() {
        val defaults = load(File(resDir, "values"))
        assertTrue("no default strings found", defaults.size > 100)
        val locales = resDir.listFiles { f -> f.isDirectory && f.name.startsWith("values-") }.orEmpty()
            .filter { dir -> dir.listFiles { f -> f.name.startsWith("strings") }.orEmpty().isNotEmpty() }
        assertTrue("no locales found", locales.size >= 12)

        val problems = mutableListOf<String>()
        locales.sortedBy { it.name }.forEach { dir ->
            val loc = load(dir)
            defaults.forEach { (name, def) ->
                val tr = loc[name]
                when {
                    tr == null -> problems += "${dir.name}: missing $name"
                    def is Res.Str && tr is Res.Str && def.formatted &&
                        placeholders(def.text) != placeholders(tr.text) ->
                        problems += "${dir.name}: $name placeholders ${placeholders(tr.text)} != ${placeholders(def.text)}"
                    def is Res.Plural && tr is Res.Plural && placeholders(def.other) != placeholders(tr.other) ->
                        problems += "${dir.name}: plural $name placeholders differ"
                    def is Res.Array && tr is Res.Array && def.size != tr.size ->
                        problems += "${dir.name}: array $name has ${tr.size} items, expected ${def.size}"
                    def::class != tr::class -> problems += "${dir.name}: $name has a different resource type"
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
