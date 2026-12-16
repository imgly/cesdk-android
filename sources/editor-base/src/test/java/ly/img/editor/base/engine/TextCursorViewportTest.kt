package ly.img.editor.base.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class TextCursorViewportTest {
    @Test
    fun aCursorAboveTheViewportPansToTheTopEdge() {
        assertEquals(-10f, textCursorViewportOffset(90f, viewportTop = 50f, viewportBottom = 340f))
    }

    @Test
    fun aCursorBelowTheViewportPansToTheBottomEdge() {
        assertEquals(20f, textCursorViewportOffset(310f, viewportTop = 50f, viewportBottom = 340f))
    }

    @Test
    fun aVisibleCursorDoesNotPan() {
        assertEquals(0f, textCursorViewportOffset(105f, viewportTop = 50f, viewportBottom = 340f))
    }

    @Test
    fun aViewportSmallerThanTheMarginsCentersTheCursor() {
        assertEquals(-15f, textCursorViewportOffset(60f, viewportTop = 50f, viewportBottom = 100f))
    }

    @Test
    fun aMissingCursorOrViewportDoesNotPan() {
        assertEquals(0f, textCursorViewportOffset(0f, viewportTop = 50f, viewportBottom = 340f))
        assertEquals(0f, textCursorViewportOffset(90f, viewportTop = 50f, viewportBottom = 50f))
    }
}
