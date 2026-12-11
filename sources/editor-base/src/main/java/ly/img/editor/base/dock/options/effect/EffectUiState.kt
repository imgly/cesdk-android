package ly.img.editor.base.dock.options.effect

import androidx.annotation.StringRes
import ly.img.editor.base.engine.DesignBlockWithProperties
import ly.img.editor.base.engine.EffectGroup
import ly.img.editor.base.engine.combineWithValues
import ly.img.editor.base.engine.customShaderParameterProperties
import ly.img.editor.base.engine.getGroup
import ly.img.editor.base.engine.getProperties
import ly.img.editor.core.R
import ly.img.editor.core.library.LibraryCategory
import ly.img.editor.core.ui.library.AppearanceAssetSourceType
import ly.img.editor.core.ui.library.AppearanceLibraryCategory
import ly.img.editor.core.ui.library.getMeta
import ly.img.editor.core.ui.library.state.WrappedAsset
import ly.img.engine.BlurType
import ly.img.engine.Color
import ly.img.engine.DesignBlock
import ly.img.engine.EffectType
import ly.img.engine.Engine

data class EffectUiState(
    @StringRes val titleRes: Int,
    val selectedAssetKey: String?,
    val effect: DesignBlockWithProperties?,
    val libraryCategory: LibraryCategory,
) {
    fun getAssetKey(asset: WrappedAsset): String? = when (asset.assetSourceType) {
        AppearanceAssetSourceType.Filter -> {
            // The merged `ly.img.filter` source contains both LUT and duotone assets. Duotone
            // assets carry `lightColor` / `darkColor` metadata — LUT assets don't.
            val darkColor = asset.asset.getMeta("darkColor")
            val lightColor = asset.asset.getMeta("lightColor")
            if (darkColor != null && lightColor != null) {
                buildDuotoneUri(
                    darkColor = Color.fromHex(darkColor),
                    lightColor = Color.fromHex(lightColor),
                )
            } else {
                asset.asset.id
            }
        }
        AppearanceAssetSourceType.FxEffect -> {
            asset.asset.getMeta("effectType")
        }
        AppearanceAssetSourceType.Blur -> {
            asset.asset.getMeta("blurType")
        }
        else -> null
    }

    companion object {
        private fun getBlur(
            engine: Engine,
            designBlock: DesignBlock,
        ): Pair<DesignBlock, BlurType>? {
            if (engine.block.isBlurEnabled(designBlock).not()) return null
            val blur = engine.block.getBlur(designBlock) ?: return null
            val blurType = BlurType.getOrNull(engine.block.getType(blur)) ?: return null
            return blur to blurType
        }

        private fun getEffect(
            engine: Engine,
            designBlock: DesignBlock,
            isFilter: Boolean,
        ): Pair<DesignBlock, EffectType>? {
            val neededGroup = if (isFilter) EffectGroup.Filter else EffectGroup.FxEffect
            val effects = engine.block.getEffects(designBlock).mapNotNull { effect ->
                EffectType.getOrNull(engine.block.getType(effect))?.let { effect to it }
            }
            effects.firstOrNull { (_, type) -> type.getGroup() == neededGroup }?.let { return it }
            // A custom shader is a group of its own, so an FX effect that the user picks does not replace it. Its
            // parameters show when the block has no FX effect and the source lists an asset for it.
            return effects
                .takeUnless { isFilter }
                ?.firstOrNull { (effect, type) ->
                    type == EffectType.CustomShader && engine.customShaderParameterProperties(effect).isNotEmpty()
                }
        }

        private fun getEffectUri(
            engine: Engine,
            effect: DesignBlockWithProperties?,
        ): String? {
            effect ?: return null
            return when (val filterType = effect.objectType) {
                EffectType.DuoToneFilter -> {
                    val darkColor = engine.block.getColor(effect.designBlock, "${filterType.key}/darkColor")
                    val lightColor = engine.block.getColor(effect.designBlock, "${filterType.key}/lightColor")
                    buildDuotoneUri(darkColor, lightColor)
                }
                EffectType.LutFilter -> {
                    val filterId = engine.block.getString(effect.designBlock, "${filterType.key}/filterId")
                    filterId.ifEmpty { null }
                }
                else -> filterType.key
            }
        }

        private fun buildDuotoneUri(
            darkColor: Color,
            lightColor: Color,
        ): String = "DuotoneFilter:$darkColor:$lightColor"

        /**
         * Create a EffectUiState instance based on the given Block and Engine.
         */
        fun create(
            designBlock: DesignBlock,
            engine: Engine,
            libraryCategory: LibraryCategory,
        ): EffectUiState {
            val effect = if (libraryCategory == AppearanceLibraryCategory.Blur) {
                getBlur(
                    engine = engine,
                    designBlock = designBlock,
                )?.let { (blur, blurType) ->
                    DesignBlockWithProperties(
                        designBlock = blur,
                        objectType = blurType,
                        properties = blurType.getProperties().combineWithValues(engine, blur),
                    )
                }
            } else {
                getEffect(
                    engine = engine,
                    designBlock = designBlock,
                    isFilter = libraryCategory == AppearanceLibraryCategory.Filters,
                )?.let { (effect, effectType) ->
                    DesignBlockWithProperties(
                        designBlock = effect,
                        objectType = effectType,
                        properties = if (effectType == EffectType.CustomShader) {
                            engine.customShaderParameterProperties(effect)
                        } else {
                            effectType.getProperties()
                        }.combineWithValues(engine, effect),
                    )
                }
            }
            val titleRes = when (libraryCategory) {
                AppearanceLibraryCategory.FxEffects -> R.string.ly_img_editor_sheet_effect_title
                AppearanceLibraryCategory.Filters -> R.string.ly_img_editor_sheet_filter_title
                AppearanceLibraryCategory.Blur -> R.string.ly_img_editor_sheet_blur_title
                else -> throw IllegalArgumentException("Unsupported library category: $libraryCategory")
            }
            return EffectUiState(
                titleRes = titleRes,
                selectedAssetKey = getEffectUri(engine, effect),
                effect = effect,
                libraryCategory = libraryCategory,
            )
        }
    }
}
