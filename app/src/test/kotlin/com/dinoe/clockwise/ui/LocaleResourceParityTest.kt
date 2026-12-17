package com.dinoe.clockwise.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class LocaleResourceParityTest {
    private val resDir: File by lazy {
        listOf(File("src/main/res"), File("app/src/main/res"))
            .firstOrNull { File(it, "values/strings.xml").isFile }
            ?: error("Could not locate app/src/main/res from " + File(".").absolutePath)
    }

    private val locales = listOf("values", "values-en", "values-zh-rTW", "values-zh-rCN")

    private val stringFiles = listOf(
        "strings.xml",
        "strings_ui_ai.xml",
        "strings_ui_ai_edit.xml",
        "strings_ui_alarm.xml",
        "strings_ui_calendar.xml",
        "strings_ui_extensions.xml",
        "strings_ui_onboarding.xml",
        "strings_ui_settings.xml",
        "strings_ui_tags.xml",
        "strings_ui_update.xml",
        "strings_widget.xml",
    )

    private data class ParsedResources(
        val strings: Map<String, String>,
        val plurals: Map<String, Map<String, String>>,
    )

    private fun parse(file: File): ParsedResources {
        assertTrue("Missing resource file: " + file.path, file.isFile)
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val root = document.documentElement
        val strings = linkedMapOf<String, String>()
        val plurals = linkedMapOf<String, Map<String, String>>()
        val children = root.childNodes
        for (index in 0 until children.length) {
            val element = children.item(index) as? Element ?: continue
            val name = element.getAttribute("name")
            when (element.tagName) {
                "string" -> strings[name] = element.textContent
                "plurals" -> {
                    val quantities = linkedMapOf<String, String>()
                    val items = element.childNodes
                    for (itemIndex in 0 until items.length) {
                        val item = items.item(itemIndex) as? Element ?: continue
                        if (item.tagName == "item") {
                            quantities[item.getAttribute("quantity")] = item.textContent
                        }
                    }
                    plurals[name] = quantities
                }
            }
        }
        return ParsedResources(strings, plurals)
    }

    private fun parseAll(fileName: String): Map<String, ParsedResources> =
        locales.associateWith { locale -> parse(File(resDir, "$locale/$fileName")) }

    private fun specifiers(text: String): List<String> =
        FormatSpecifier.findAll(text).map { it.value }.toList()

    @Test
    fun allElevenStringFilesExistInAllFourLocalesAndParse() {
        assertEquals(11, stringFiles.size)
        stringFiles.forEach { fileName ->
            locales.forEach { locale ->
                val file = File(resDir, "$locale/$fileName")
                assertTrue("Missing $locale/$fileName", file.isFile)
                parse(file)
            }
        }
    }

    @Test
    fun resourceKeySetsAreIdenticalAcrossLocales() {
        stringFiles.forEach { fileName ->
            val parsed = parseAll(fileName)
            val english = parsed.getValue("values")
            locales.drop(1).forEach { locale ->
                val localized = parsed.getValue(locale)
                assertEquals(
                    "$locale/$fileName string keys differ from values/$fileName",
                    english.strings.keys,
                    localized.strings.keys,
                )
                assertEquals(
                    "$locale/$fileName plural keys differ from values/$fileName",
                    english.plurals.keys,
                    localized.plurals.keys,
                )
            }
        }
    }

    @Test
    fun stringFormatSpecifiersMatchAcrossLocales() {
        stringFiles.forEach { fileName ->
            val parsed = parseAll(fileName)
            val english = parsed.getValue("values").strings
            locales.drop(1).forEach { locale ->
                val localized = parsed.getValue(locale).strings
                english.forEach { (key, englishText) ->
                    val localizedText = localized[key] ?: return@forEach
                    assertEquals(
                        "$locale/$fileName:$key format specifiers differ",
                        specifiers(englishText),
                        specifiers(localizedText),
                    )
                }
            }
        }
    }

    @Test
    fun everyPluralHasOtherAndSharedQuantitiesKeepFormatSpecifiers() {
        stringFiles.forEach { fileName ->
            val parsed = parseAll(fileName)
            val english = parsed.getValue("values").plurals
            english.keys.forEach { pluralName ->
                val byLocale = locales.associateWith { parsed.getValue(it).plurals.getValue(pluralName) }
                byLocale.forEach { (locale, quantities) ->
                    assertTrue(
                        "$locale/$fileName:$pluralName has no other quantity",
                        quantities.containsKey("other"),
                    )
                }
                val allQuantities = byLocale.values.flatMap { it.keys }.toSet()
                allQuantities.forEach { quantity ->
                    val present = byLocale.filterValues { it.containsKey(quantity) }
                    if (present.size < 2) return@forEach
                    val expected = specifiers(present.values.first().getValue(quantity))
                    present.forEach { (locale, quantities) ->
                        assertEquals(
                            "$locale/$fileName:$pluralName quantity=$quantity format specifiers differ",
                            expected,
                            specifiers(quantities.getValue(quantity)),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun explicitEnglishLocaleMatchesTheEnglishDefaultText() {
        stringFiles.forEach { fileName ->
            val parsed = parseAll(fileName)
            val englishDefault = parsed.getValue("values")
            val explicitEnglish = parsed.getValue("values-en")
            assertEquals(
                "values-en/$fileName strings differ from values/$fileName",
                englishDefault.strings,
                explicitEnglish.strings,
            )
            assertEquals(
                "values-en/$fileName plurals differ from values/$fileName",
                englishDefault.plurals,
                explicitEnglish.plurals,
            )
        }
    }

    @Test
    fun englishDefaultAndLanguageLabelsAreAsExpected() {
        val english = parse(File(resDir, "values/strings.xml")).strings
        assertEquals("Today", english["today"])
        assertEquals("Untitled chat", english["ai_sessions_default_title"])

        val expectedLabels = mapOf(
            "values" to "Simplified Chinese",
            "values-en" to "Simplified Chinese",
            "values-zh-rTW" to "簡體中文",
            "values-zh-rCN" to "简体中文",
        )
        expectedLabels.forEach { (locale, expected) ->
            val labels = parse(File(resDir, "$locale/strings.xml")).strings
            assertNotNull("$locale is missing language_simplified_chinese", labels["language_simplified_chinese"])
            assertEquals(expected, labels["language_simplified_chinese"])
        }
    }

    private companion object {
        val FormatSpecifier = Regex("""%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z%]""")
    }
}
