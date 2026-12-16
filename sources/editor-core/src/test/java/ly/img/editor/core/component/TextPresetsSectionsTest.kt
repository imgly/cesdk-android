package ly.img.editor.core.component

import ly.img.editor.core.library.AssetType
import ly.img.editor.core.library.LibraryContent
import ly.img.editor.core.library.data.AssetSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPresetsSectionsTest {
    private val custom = AssetSourceType("ly.img.text.designs.custom")
    private val registered = listOf(
        AssetSourceType.TextPlain.sourceId,
        AssetSourceType.TextStyles.sourceId,
        AssetSourceType.TextCurves.sourceId,
    )
    private val designs = listOf(AssetSourceType.TextDesigns.sourceId, custom.sourceId)

    // @requirement(text-on-path/text-design-presets/hidden-from-default-styles-picker)
    @Test
    fun aTextChainFrameGetsPlainAndDecorativeStyles() {
        assertEquals(
            listOf(LibraryContent.plainTextFlatSection, LibraryContent.textStylesSection),
            textPresetsSections(registered + designs, inTextChain = true),
        )
    }

    // @requirement(text-on-path/text-design-presets/hidden-from-default-styles-picker)
    @Test
    fun aTextBlockOutsideAChainKeepsTheCurvedText() {
        assertEquals(
            listOf(
                LibraryContent.plainTextFlatSection,
                LibraryContent.textStylesSection,
                LibraryContent.curvedTextSection,
            ),
            textPresetsSections(registered, inTextChain = false),
        )
    }

    // @requirement(text-on-path/text-design-presets/hidden-from-default-styles-picker)
    @Test
    fun aTextChainFrameNeedsAPlainOrStylesSource() {
        val curvesOnly = listOf(AssetSourceType.TextCurves.sourceId)
        assertTrue(textPresetsSections(curvesOnly, inTextChain = true).isEmpty())
        assertEquals(listOf(LibraryContent.curvedTextSection), textPresetsSections(curvesOnly, inTextChain = false))
        assertTrue(textPresetsSections(designs, inTextChain = true).isEmpty())
        assertEquals(
            listOf(LibraryContent.textStylesSection),
            textPresetsSections(curvesOnly + AssetSourceType.TextStyles.sourceId, inTextChain = true),
        )
        assertEquals(
            listOf(LibraryContent.plainTextFlatSection),
            textPresetsSections(listOf(AssetSourceType.TextPlain.sourceId), inTextChain = true),
        )
    }

    // @requirement(text-on-path/text-design-presets/registered-designs-in-styles)
    @Test
    fun registeredDesignsJoinTheDefaultStylesWithoutLibraryConfiguration() {
        for (sources in listOf(designs.take(1), designs.drop(1), designs)) {
            val sections = textPresetsSections(sources + "brand.styles", inTextChain = false)
            assertEquals(sources, sections.map { it.sourceTypes.single().sourceId })
            assertTrue(sections.all { it.assetType == AssetType.TextStylePreset })
        }
    }
}
