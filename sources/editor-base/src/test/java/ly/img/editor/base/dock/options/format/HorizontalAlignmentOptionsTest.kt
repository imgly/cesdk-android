package ly.img.editor.base.dock.options.format

import ly.img.engine.HorizontalAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HorizontalAlignmentOptionsTest {
    @Test
    fun `the sheets offer Justify between Right and Auto, as the web editor does`() {
        assertEquals(
            listOf(
                HorizontalAlignment.Left,
                HorizontalAlignment.Center,
                HorizontalAlignment.Right,
                HorizontalAlignment.Justify,
                HorizontalAlignment.Auto,
            ),
            editorHorizontalAlignments,
        )
    }

    @Test
    fun `Justify is disabled for text on a path`() {
        assertFalse(isHorizontalAlignmentEnabled(HorizontalAlignment.Justify, isTextOnPath = true))
    }

    @Test
    fun `Justify is enabled for plain text`() {
        assertTrue(isHorizontalAlignmentEnabled(HorizontalAlignment.Justify, isTextOnPath = false))
    }

    @Test
    fun `the other alignments stay enabled for text on a path`() {
        editorHorizontalAlignments
            .filter { it != HorizontalAlignment.Justify }
            .forEach { assertTrue("$it", isHorizontalAlignmentEnabled(it, isTextOnPath = true)) }
    }
}
