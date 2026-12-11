package ly.img.editor.core.component

import ly.img.engine.DesignBlockType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InspectorBarMultiSelectionTest {
    private val text = DesignBlockType.Text.key
    private val graphic = DesignBlockType.Graphic.key

    @Test
    fun layerAndFillStrokeShowForSeveralBlocks() {
        assertTrue(isShownForSeveralBlocks(InspectorBar.Button.Id.layer, listOf(text, graphic)))
        assertTrue(isShownForSeveralBlocks(InspectorBar.Button.Id.fillStroke, listOf(text, graphic)))
    }

    @Test
    fun formatTextShowsOnlyWhenEveryBlockIsText() {
        assertTrue(isShownForSeveralBlocks(InspectorBar.Button.Id.formatText, listOf(text, text)))
        assertFalse(isShownForSeveralBlocks(InspectorBar.Button.Id.formatText, listOf(text, graphic)))
    }

    @Test
    fun aButtonWithoutAListSetterHides() {
        assertFalse(isShownForSeveralBlocks(InspectorBar.Button.Id.crop, listOf(graphic, graphic)))
        assertFalse(isShownForSeveralBlocks(InspectorBar.Button.Id.duplicate, listOf(graphic, graphic)))
    }

    @Test
    fun textHighlightHidesForSeveralTexts() {
        assertFalse(isShownForSeveralBlocks(InspectorBar.Button.Id.textHighlight, listOf(text, text)))
    }
}
