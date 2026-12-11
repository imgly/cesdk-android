package ly.img.editor.base.dock.options.format

import ly.img.engine.FontUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class FontLimitsTest {
    @Test
    fun `no limits keep the default ranges`() {
        assertEquals(6f..Float.POSITIVE_INFINITY, fontSizeRange(FontUnit.POINT, 0f, 0f, dpi = 300f))
        assertEquals(8f..Float.POSITIVE_INFINITY, fontSizeRange(FontUnit.PIXEL, 0f, 0f, dpi = 300f))
    }

    @Test
    fun `limits in points set the range`() {
        assertEquals(10f..40f, fontSizeRange(FontUnit.POINT, 10f, 40f, dpi = 300f))
        assertEquals(10f..Float.POSITIVE_INFINITY, fontSizeRange(FontUnit.POINT, 10f, 0f, dpi = 72f))
        assertEquals(6f..40f, fontSizeRange(FontUnit.POINT, 0f, 40f, dpi = 72f))
    }

    @Test
    fun `pixel unit converts the limits with the scene dpi`() {
        assertEquals(20f..80f, fontSizeRange(FontUnit.PIXEL, 10f, 40f, dpi = 144f))
    }

    @Test
    fun `maximum wins when it is smaller than the minimum`() {
        assertEquals(12f..12f, fontSizeRange(FontUnit.POINT, 20f, 12f, dpi = 72f))
    }

    @Test
    fun `maximum below the default minimum lowers the range start`() {
        assertEquals(4f..4f, fontSizeRange(FontUnit.POINT, 0f, 4f, dpi = 72f))
    }

    @Test
    fun `empty allowed list keeps every font`() {
        assertEquals(listOf("A", "B"), filterAllowedTypefaces(listOf("A", "B"), emptyList()) { it })
    }

    @Test
    fun `allowed list keeps only the named typefaces`() {
        assertEquals(listOf("B"), filterAllowedTypefaces(listOf("A", "B", "C"), listOf("B", "Z")) { it })
    }

    @Test
    fun `no limits keep every preset`() {
        val range = fontSizeRange(FontUnit.POINT, 0f, 0f, dpi = 72f)
        assertEquals(listOf(14f, 18f, 22f), filterFontSizePresets(listOf(14f, 18f, 22f), range) { it })
    }

    @Test
    fun `presets outside the limits are hidden`() {
        val range = fontSizeRange(FontUnit.POINT, 16f, 20f, dpi = 72f)
        assertEquals(listOf(18f), filterFontSizePresets(listOf(14f, 18f, 22f), range) { it })
    }

    @Test
    fun `preset filter uses the unit the control shows`() {
        // 10pt..20pt is 20px..40px at 144 dpi, so only the 22px preset fits.
        val range = fontSizeRange(FontUnit.PIXEL, 10f, 20f, dpi = 144f)
        assertEquals(listOf(22f), filterFontSizePresets(listOf(14f, 18f, 22f), range) { it })
    }
}
