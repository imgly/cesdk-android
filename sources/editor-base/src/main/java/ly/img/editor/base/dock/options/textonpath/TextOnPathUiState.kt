package ly.img.editor.base.dock.options.textonpath

import androidx.compose.runtime.Immutable
import ly.img.editor.base.dock.options.format.VerticalAlignment
import ly.img.editor.base.engine.TextPathLayout
import ly.img.editor.base.engine.textPathLayout
import ly.img.editor.core.library.AssetType
import ly.img.editor.core.library.data.AssetSourceType
import ly.img.editor.core.ui.library.state.WrappedAsset
import ly.img.engine.Asset
import ly.img.engine.AssetContext
import ly.img.engine.DesignBlock
import ly.img.engine.Engine
import ly.img.engine.FindAssetsQuery
import ly.img.engine.HorizontalAlignment

@Immutable
data class TextOnPathUiState(
    val curves: List<WrappedAsset>,
    val hasPath: Boolean,
    val horizontalAlignment: HorizontalAlignment,
    val effectiveHorizontalAlignment: HorizontalAlignment,
    val verticalAlignment: VerticalAlignment,
    val isFlipped: Boolean,
    val offset: Float,
) {
    internal var hasArtwork: Boolean = false
        private set

    internal var hasTextDesign: Boolean = false
        private set

    override fun equals(other: Any?): Boolean = this === other ||
        other is TextOnPathUiState &&
        curves == other.curves &&
        hasPath == other.hasPath &&
        horizontalAlignment == other.horizontalAlignment &&
        effectiveHorizontalAlignment == other.effectiveHorizontalAlignment &&
        verticalAlignment == other.verticalAlignment &&
        isFlipped == other.isFlipped &&
        offset.compareTo(other.offset) == 0 &&
        hasArtwork == other.hasArtwork &&
        hasTextDesign == other.hasTextDesign

    override fun hashCode(): Int {
        var result = curves.hashCode()
        result = 31 * result + hasPath.hashCode()
        result = 31 * result + horizontalAlignment.hashCode()
        result = 31 * result + effectiveHorizontalAlignment.hashCode()
        result = 31 * result + verticalAlignment.hashCode()
        result = 31 * result + isFlipped.hashCode()
        result = 31 * result + offset.hashCode()
        result = 31 * result + hasArtwork.hashCode()
        result = 31 * result + hasTextDesign.hashCode()
        return result
    }

    companion object {
        const val SOURCE_ID = "ly.img.text.curves"

        suspend fun create(
            designBlock: DesignBlock,
            engine: Engine,
            locale: String,
        ): TextOnPathUiState {
            val pathLayout = engine.block.textPathLayout(designBlock)
            val hasArtwork = pathLayout == TextPathLayout.Artwork
            val hasPath = pathLayout != TextPathLayout.None
            return TextOnPathUiState(
                curves = if (hasArtwork) emptyList() else findCurves(designBlock, engine, locale, hasPath),
                hasPath = hasPath,
                horizontalAlignment = HorizontalAlignment.valueOf(
                    engine.block.getEnum(designBlock, "text/horizontalAlignment"),
                ),
                effectiveHorizontalAlignment = engine.block.getTextEffectiveHorizontalAlignment(designBlock),
                verticalAlignment = VerticalAlignment.valueOf(
                    engine.block.getEnum(designBlock, "text/verticalAlignment"),
                ),
                isFlipped = engine.block.getTextOnPathFlipped(designBlock),
                offset = engine.block.getTextOnPathOffset(designBlock),
            ).also {
                it.hasArtwork = hasArtwork
                it.hasTextDesign = hasArtwork && engine.block.getString(designBlock, "text/designPreset").isNotEmpty()
            }
        }

        private suspend fun findCurves(
            designBlock: DesignBlock,
            engine: Engine,
            locale: String,
            hasPath: Boolean,
        ): List<WrappedAsset> {
            // A manually edited path clears the hint, so it highlights neither None (a path exists) nor a tile.
            val externalRef = engine.block.getString(designBlock, "text/pathExternalRef")
            val assetSourceType = AssetSourceType(SOURCE_ID)
            val noneAsset = WrappedAsset.GenericAsset(
                asset = Asset(
                    id = "none",
                    context = AssetContext(sourceId = SOURCE_ID),
                    active = !hasPath,
                ),
                assetSourceType = assetSourceType,
                assetType = AssetType.Shape,
                isNone = true,
            )
            if (SOURCE_ID !in engine.asset.findAllSources()) {
                return listOf(noneAsset)
            }
            val curves = engine.asset.findAssets(
                sourceId = SOURCE_ID,
                query = FindAssetsQuery(
                    perPage = Int.MAX_VALUE,
                    page = 0,
                    locale = locale,
                ),
            ).assets.map {
                WrappedAsset.GenericAsset(
                    asset = it.copy(active = externalRef.isNotEmpty() && it.externalRef() == externalRef),
                    assetSourceType = assetSourceType,
                    assetType = AssetType.Shape,
                )
            }
            return listOf(noneAsset) + curves
        }

        private fun Asset.externalRef(): String = "$SOURCE_ID|$id"
    }
}
