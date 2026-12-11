package ly.img.editor.core.component

import ly.img.editor.core.library.LibraryContent
import ly.img.editor.core.library.data.AssetSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPresetsSectionsTest {
    @Test
    fun aTextChainFrameGetsNoTextDesignsAndNoCurvedText() {
        assertEquals(
            listOf(LibraryContent.plainTextFlatSection, LibraryContent.textStylesSection),
            textPresetsSections(inTextChain = true),
        )
    }

    @Test
    fun aTextBlockOutsideAChainKeepsTheCurvedText() {
        assertEquals(
            listOf(
                LibraryContent.plainTextFlatSection,
                LibraryContent.textStylesSection,
                LibraryContent.textDesignsSection,
                LibraryContent.curvedTextSection,
            ),
            textPresetsSections(inTextChain = false),
        )
    }

    @Test
    fun aTextChainFrameNeedsAPlainOrStylesSource() {
        val curvesOnly = listOf(AssetSourceType.TextCurves.sourceId)
        assertFalse(hasTextPresetSources(curvesOnly, inTextChain = true))
        assertTrue(hasTextPresetSources(curvesOnly, inTextChain = false))
        val designsOnly = listOf(AssetSourceType.TextDesigns.sourceId)
        assertFalse(hasTextPresetSources(designsOnly, inTextChain = true))
        assertTrue(hasTextPresetSources(designsOnly, inTextChain = false))
        assertTrue(hasTextPresetSources(curvesOnly + AssetSourceType.TextStyles.sourceId, inTextChain = true))
        assertTrue(hasTextPresetSources(listOf(AssetSourceType.TextPlain.sourceId), inTextChain = true))
    }
}
