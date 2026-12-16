package ly.img.editor.core.ui.library

import ly.img.editor.core.library.data.AssetSourceType
import ly.img.engine.Asset
import ly.img.engine.AssetPayload
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextDesignAssetTest {
    private val source = AssetSourceType("brand.styles")
    private val rules = """{"version":1,"layout":"pathRows","lineBreak":"newlines","rows":[]}"""
    private val properties = """{"text/designPreset":"brand.title"}"""

    @Test
    fun aMixedSourceIdentifiesDesignsByTheirOwnRulesAndMatchingId() {
        val preset = """{"blockType":"//ly.img.ubq/text","properties":$properties,"textDesignRules":$rules}"""
        assertTrue(asset(preset).isTextDesign(source))
        assertFalse(asset(preset).copy(id = "other").isTextDesign(source))
        assertFalse(asset(preset.replace("/text", "/caption")).isTextDesign(source))
        assertFalse(asset("""{"properties":$properties}""").isTextDesign(source))
        assertFalse(asset("""{"textDesignRules":$rules}""").isTextDesign(source))
        assertFalse(asset("""{"properties":{"text/text":"Title"}}""").isTextDesign(AssetSourceType.TextDesigns))
    }

    @Test
    fun missingOrMalformedPayloadsAreNotDesigns() {
        assertFalse(asset(null).isTextDesign(source))
        assertFalse(asset("{").isTextDesign(source))
    }

    @Test
    fun theEngineValidatesRulesBeforeTheEditorChangesAnything() {
        assertTrue(asset("""{"properties":$properties,"textDesignRules":null}""").isTextDesign(source))
        assertTrue(asset("""{"blockType":"","properties":$properties,"textDesignRules":$rules}""").isTextDesign(source))
    }

    @Test
    fun olderCatalogsCanReferenceBuiltInRulesByIdOnlyInTheShippedSources() {
        val id = "imgly_text_design_blocks"
        val blocks = asset("""{"properties":{"text/designPreset":"$id"}}""").copy(id = id)
        assertTrue(blocks.isTextDesign(AssetSourceType.TextDesigns))
        assertTrue(blocks.isTextDesign(AssetSourceType.TextStyles))
        assertFalse(blocks.isTextDesign(source))
    }

    private fun asset(preset: String?) = Asset(id = "brand.title", context = null, payload = AssetPayload(stylePreset = preset))
}
