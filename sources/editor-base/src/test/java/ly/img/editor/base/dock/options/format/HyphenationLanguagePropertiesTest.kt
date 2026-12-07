package ly.img.editor.base.dock.options.format

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class HyphenationLanguagePropertiesTest {
    private fun tags(
        languages: List<String>,
        current: String,
        locale: Locale,
    ) = hyphenationLanguageProperties(languages, current, locale).map { it.value }

    // The engine lists the tags in tag order; the picker must follow the names the user reads.
    // @requirement(text-hyphenation/language-picker/sorted-by-name)
    @Test
    fun ordersNamesAlphabeticallyInEnglish() {
        assertEquals(
            listOf("eu", "en", "fr", "el", "cy"), // Basque, English, French, Greek, Welsh
            tags(listOf("cy", "el", "en", "eu", "fr"), "", Locale.ENGLISH),
        )
    }

    @Test
    fun ordersNamesAlphabeticallyInGerman() {
        assertEquals(
            listOf("eu", "en", "fr", "el", "cy"), // Baskisch, Englisch, Französisch, Griechisch, Walisisch
            tags(listOf("cy", "el", "en", "eu", "fr"), "", Locale.GERMAN),
        )
    }

    @Test
    fun sortsACurrentTagOutsideTheListWithTheOthers() {
        assertEquals(
            listOf("eu", "nl", "cy"), // Basque, Dutch, Welsh
            tags(listOf("cy", "eu"), "nl", Locale.ENGLISH),
        )
    }
}
