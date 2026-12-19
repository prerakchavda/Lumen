package com.seerflix.tv.core.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * Translations live in Kotlin, so nothing at build time checks them against English. A translated
 * string with different format arguments either throws when it is shown or shows the wrong value.
 */
class TranslationParityTest {

    private val english = stringsForLanguage("en")
    private val translations = TRANSLATED_LANGUAGES.associateWith(::stringsForLanguage)

    @Test
    fun `every supported language has its own strings`() {
        assertEquals(TRANSLATED_LANGUAGES + "en", SupportedLanguages.map { it.first }.toSet())
        translations.forEach { (code, strings) -> assertEquals(code, strings.languageCode) }
    }

    @Test
    fun `translations take the same format arguments as English`() {
        val mismatches = translations.flatMap { (code, strings) ->
            textFields().mapNotNull { field ->
                val expected = formatArguments(field.get(english) as String)
                val actual = formatArguments(field.get(strings) as String)
                "$code.${field.name}: expected $expected but was $actual".takeIf { expected != actual }
            }
        }
        assertTrue(mismatches.joinToString("\n", prefix = "Format arguments differ:\n"), mismatches.isEmpty())
    }

    @Test
    fun `no translation is blank where English has text`() {
        val blanks = translations.flatMap { (code, strings) ->
            textFields().mapNotNull { field ->
                val blank = (field.get(strings) as String).isBlank() && (field.get(english) as String).isNotBlank()
                "$code.${field.name}".takeIf { blank }
            }
        }
        assertTrue("Blank translations: $blanks", blanks.isEmpty())
    }

    private fun textFields() = UiStrings::class.java.declaredFields
        .filter { it.type == String::class.java && !Modifier.isStatic(it.modifiers) }
        .onEach { it.isAccessible = true }
        .also { assertTrue("UiStrings exposes no text", it.isNotEmpty()) }

    /** Sorted conversions such as `[d, s]`; `%%` is a literal percent sign and takes no argument. */
    private fun formatArguments(text: String): List<String> =
        FORMAT_SPECIFIER.findAll(text.replace("%%", "")).map { it.groupValues[1] }.sorted().toList()

    private companion object {
        val TRANSLATED_LANGUAGES = setOf("es", "fr", "de", "ja")
        val FORMAT_SPECIFIER = Regex("""%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?([a-zA-Z])""")
    }
}
