package ly.img.editor.base.dock.options.transition

import androidx.compose.runtime.Immutable
import ly.img.editor.base.engine.DesignBlockWithProperties
import ly.img.editor.base.engine.PropertyAndValue
import ly.img.editor.base.engine.PropertyValueType
import ly.img.editor.base.engine.customShaderParameterProperties
import ly.img.editor.base.engine.toPropertyAndValueList
import ly.img.editor.base.timeline.state.hasRealTransition
import ly.img.editor.core.library.AssetType
import ly.img.editor.core.library.data.AssetSourceType
import ly.img.editor.core.ui.library.getMeta
import ly.img.editor.core.ui.library.state.WrappedAsset
import ly.img.engine.DesignBlock
import ly.img.engine.Engine
import ly.img.engine.FindAssetsQuery
import ly.img.engine.TransitionType
import java.util.Locale

@Immutable
data class TransitionUiState(
    val outgoingBlock: DesignBlock,
    val transitions: List<WrappedAsset>,
    val selectedTransition: DesignBlockWithProperties?,
    val hasTransitionsInTrack: Boolean,
) {
    companion object {
        const val SOURCE_ID = "ly.img.transitions"
        private const val CUSTOM_SHADER_TYPE = "custom-shader"

        suspend fun create(
            outgoingBlock: DesignBlock,
            engine: Engine,
            locale: String,
        ): TransitionUiState {
            val assets = engine.asset.findAssets(
                sourceId = SOURCE_ID,
                query = FindAssetsQuery(perPage = Int.MAX_VALUE, page = 0, locale = locale),
            ).assets.map {
                WrappedAsset.GenericAsset(it, AssetSourceType(SOURCE_ID), AssetType.Transition, isNone = it.getMeta("type") == "none")
            }
            val transition = engine.block.getTransition(outgoingBlock)
            val selectedAsset = transition.takeIf(engine.block::isValid)?.let { block ->
                // Every custom-shader preset has the same block type, so only the source's active flag tells them apart.
                // The source sets it only while the clip is selected. A program that no preset lists selects none.
                assets.firstOrNull { it.asset.active }?.asset ?: run {
                    val type = engine.block.getType(block).substringAfterLast("/")
                    assets.firstOrNull { it.asset.getMeta("type") == type && type != CUSTOM_SHADER_TYPE }?.asset
                }
            }
            val type = selectedAsset?.getMeta("type")?.takeIf { it != "none" }?.let { key ->
                TransitionType.values().firstOrNull { it.key.substringAfterLast('/') == key }
            }
            val selected = if (type != null) {
                DesignBlockWithProperties(
                    designBlock = transition,
                    objectType = type,
                    properties = selectedAsset.payload.properties?.toPropertyAndValueList(
                        engine = engine,
                        sourceId = SOURCE_ID,
                        asset = selectedAsset,
                    ).orEmpty().let { properties ->
                        if (type != TransitionType.CustomShader) return@let properties
                        // The asset id of a custom-shader preset is the id of its program.
                        properties.withShaderParameterLabels(engine, programId = selectedAsset.id, locale = Locale.forLanguageTag(locale))
                    },
                    // legacy way. Delete it when decision is 100% made regarding the desired approach.
//                    properties = selectedAsset.payload.properties?.let {
//                        type.getAvailableProperties().combineWithValues(
//                            engine = engine,
//                            sourceId = SOURCE_ID,
//                            asset = selectedAsset,
//                            guidance = it,
//                        )
//                    }.orEmpty(),
                    asset = selectedAsset,
                )
            } else {
                null
            }
            val children = engine.block.getParent(outgoingBlock)?.let(engine.block::getChildren).orEmpty()
            val hasTransitions = children.any { child ->
                engine.block.supportsTransition(child) && engine.hasRealTransition(child)
            }
            return TransitionUiState(
                outgoingBlock = outgoingBlock,
                transitions = assets,
                selectedTransition = selected,
                hasTransitionsInTrack = hasTransitions,
            )
        }
    }
}

/**
 * Gives the properties of the parameters of the custom-shader program [programId] the titles and option labels of the
 * program, as the effect sheet does. The asset source lists only the parameter keys and option values.
 */
private fun List<PropertyAndValue>.withShaderParameterLabels(
    engine: Engine,
    programId: String,
    locale: Locale,
): List<PropertyAndValue> {
    val labeled = engine.customShaderParameterProperties(
        programId = programId,
        keyPrefix = "transition/custom-shader/parameter",
        labelPrefix = "ly_img_editor_sheet_transition_label_custom_shader_",
        locale = locale,
    ).associateBy { it.keys.first() }
    if (labeled.isEmpty()) return this
    return map { propertyAndValue ->
        val property = propertyAndValue.property
        val shaderProperty = labeled[property.keys.first()] ?: return@map propertyAndValue
        // A float keeps the range and step of the asset property, which are the ones the engine applies.
        val valueType = shaderProperty.valueType as? PropertyValueType.StringEnum ?: property.valueType
        propertyAndValue.copy(property = property.copy(title = shaderProperty.title, valueType = valueType))
    }
}
