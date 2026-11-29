package ly.img.editor.base.ui

import androidx.compose.ui.unit.dp
import ly.img.editor.core.component.data.Height
import ly.img.editor.core.component.data.Size
import ly.img.editor.core.configuration.EditorLayout
import ly.img.editor.core.sheet.SheetStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorLayoutRuleTest {
    @Test
    fun sideBySideNeeds600dpOfWidthAndNoHeight() {
        assertTrue(EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = true, editor = Size(600.dp, 600.dp)))
        assertTrue(EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = true, editor = Size(600.dp, 360.dp)))
        assertTrue(EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = true, editor = Size(900.dp, 599.dp)))
        assertFalse(EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = true, editor = Size(599.dp, 360.dp)))
        assertFalse(EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = true, editor = Size(599.dp, 700.dp)))
        assertFalse("An unmeasured editor is stacked.", EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = true, editor = Size.Zero))
    }

    @Test
    fun sideBySideNeedsAnEditorAtLeastThreeQuartersAsWideAsTall() {
        assertTrue(EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = true, editor = Size(750.dp, 1000.dp))) // 0.75
        assertFalse(EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = true, editor = Size(749.dp, 1000.dp))) // 0.749
    }

    // @requirement(out-of-the-box-ui/side-by-side-layout/column-beside-canvas)

    @Test
    fun devicesResolveByTheirShape() {
        fun sideBySide(
            width: Int,
            height: Int,
        ) = EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = true, editor = Size(width.dp, height.dp))
        assertFalse("A tablet in portrait is stacked.", sideBySide(800, 1280))
        assertTrue("A tablet in landscape is side by side.", sideBySide(1280, 800))
        assertTrue("An open Pixel Fold is side by side.", sideBySide(852, 883))
        assertTrue("An open Pixel Fold in landscape is side by side.", sideBySide(883, 852))
        assertFalse("A folded Pixel Fold in portrait is stacked.", sideBySide(443, 994))
        assertTrue("A folded Pixel Fold in landscape is side by side.", sideBySide(994, 443))
        assertTrue("An open Galaxy Z Fold is side by side.", sideBySide(750, 832))
        assertFalse("A OnePlus Pad in portrait (0.714) is stacked.", sideBySide(857, 1200))
        assertTrue("A phone in landscape is side by side.", sideBySide(915, 412))
        assertTrue("A small phone in landscape is side by side.", sideBySide(640, 360))
        assertFalse("A phone in portrait is stacked.", sideBySide(412, 915))
        assertFalse("A small phone in portrait is stacked.", sideBySide(360, 640))
    }

    @Test
    fun sideBySideNeedsABottomPanel() {
        assertFalse(EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = false, editor = Size(2000.dp, 2000.dp)))
        assertFalse(EditorLayout.SIDE_BY_SIDE.isSideBySide(hasBottomPanel = false, editor = Size(883.dp, 852.dp)))
    }

    @Test
    fun stackedIgnoresTheSize() {
        assertFalse(EditorLayout.STACKED.isSideBySide(hasBottomPanel = true, editor = Size(2000.dp, 2000.dp)))
        assertFalse(EditorLayout.STACKED.isSideBySide(hasBottomPanel = true, editor = Size(915.dp, 412.dp)))
    }

    @Test
    fun aSideBySideColumnIsShortWhenHalfOfItAboveTheBottomSystemBarIsTooShort() {
        assertTrue(isShortSideBySideColumn(sheetAreaHeight = 529.dp, bottomSystemInset = 60.dp)) // phone at 280 dpi, taskbar
        assertFalse(isShortSideBySideColumn(sheetAreaHeight = 529.dp, bottomSystemInset = 0.dp))
        assertFalse(isShortSideBySideColumn(sheetAreaHeight = 712.dp, bottomSystemInset = 80.dp))
        assertFalse(isShortSideBySideColumn(sheetAreaHeight = 576.dp, bottomSystemInset = 60.dp)) // phone at 260 dpi, taskbar
        assertFalse(isShortSideBySideColumn(sheetAreaHeight = 552.dp, bottomSystemInset = 60.dp))
        assertTrue(isShortSideBySideColumn(sheetAreaHeight = 551.dp, bottomSystemInset = 60.dp))
        assertTrue(isShortSideBySideColumn(sheetAreaHeight = 323.dp, bottomSystemInset = 0.dp)) // Pixel 6 in landscape
    }

    @Test
    fun aSheetInAShortColumnHasNoHalfHeightAndNoFractionalMaximum() {
        val library = SheetStyle(
            isFloating = true,
            maxHeight = Height.Fraction(1F),
            isHalfExpandingEnabled = true,
            isHalfExpandedInitially = true,
        )
        assertEquals(library.copy(isHalfExpandingEnabled = false), library.inShortSideBySideColumn())
        assertEquals(SheetStyle(maxHeight = Height.Fraction(1F)), SheetStyle().inShortSideBySideColumn())
        val fixed = SheetStyle(maxHeight = Height.Exactly(200.dp))
        assertEquals(fixed, fixed.inShortSideBySideColumn())
        assertEquals(SheetStyle(maxHeight = null), SheetStyle(maxHeight = null).inShortSideBySideColumn())
    }
}
