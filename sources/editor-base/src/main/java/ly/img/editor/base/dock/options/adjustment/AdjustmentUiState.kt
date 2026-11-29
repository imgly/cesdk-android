package ly.img.editor.base.dock.options.adjustment

import ly.img.editor.base.engine.DesignBlockWithProperties
import ly.img.editor.base.engine.PropertyAndValue
import ly.img.editor.base.engine.PropertyValue
import ly.img.editor.base.engine.combineWithValues
import ly.img.editor.base.engine.findEffect
import ly.img.editor.base.engine.getProperties
import ly.img.engine.DesignBlock
import ly.img.engine.EffectType
import ly.img.engine.Engine

/**
 * @param designBlockWithProperties the values of the adjustments effect of the block it names. The block is the element,
 * not its effect.
 */
data class AdjustmentUiState(
    val designBlockWithProperties: DesignBlockWithProperties,
) {
    companion object {
        fun create(
            designBlock: DesignBlock,
            engine: Engine,
        ): AdjustmentUiState {
            val properties = EffectType.Adjustments.getProperties()
            // The first change appends the effect. A new effect has every value at 0, so the sheet shows 0 until then.
            val values = engine.block.findEffect(designBlock, EffectType.Adjustments)
                ?.let { properties.combineWithValues(engine, it) }
                ?: properties.map { PropertyAndValue(it, PropertyValue.Float(0F)) }
            return AdjustmentUiState(
                designBlockWithProperties = DesignBlockWithProperties(
                    designBlock = designBlock,
                    objectType = EffectType.Adjustments,
                    properties = values,
                ),
            )
        }
    }
}
