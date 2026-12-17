package ly.img.editor.base.ui.handler

import ly.img.editor.base.engine.changesAny
import ly.img.editor.base.engine.drawsStroke
import ly.img.editor.base.engine.editedBlocks
import ly.img.editor.base.engine.gradientColorStopsFrom
import ly.img.editor.base.engine.hasTextStroke
import ly.img.editor.base.engine.setDefaultGradient
import ly.img.editor.base.engine.setGradientColorAt
import ly.img.editor.base.engine.setGradientRotation
import ly.img.editor.base.engine.strokeStates
import ly.img.editor.base.engine.toEngineColor
import ly.img.editor.base.engine.writeStrokeColor
import ly.img.editor.base.engine.writeStrokeEnabled
import ly.img.editor.base.engine.writeStrokeWidth
import ly.img.editor.base.ui.BlockEvent.OnChangeStrokeColor
import ly.img.editor.base.ui.BlockEvent.OnChangeStrokeCornerGeometry
import ly.img.editor.base.ui.BlockEvent.OnChangeStrokeFillStyle
import ly.img.editor.base.ui.BlockEvent.OnChangeStrokeGradientColors
import ly.img.editor.base.ui.BlockEvent.OnChangeStrokeLinearGradientParams
import ly.img.editor.base.ui.BlockEvent.OnChangeStrokePosition
import ly.img.editor.base.ui.BlockEvent.OnChangeStrokeStyle
import ly.img.editor.base.ui.BlockEvent.OnChangeStrokeWidth
import ly.img.editor.base.ui.BlockEvent.OnDisableStroke
import ly.img.editor.base.ui.BlockEvent.OnEditStrokeGradientOnCanvas
import ly.img.editor.core.ui.EventsHandler
import ly.img.editor.core.ui.engine.canPaintStrokeWithFill
import ly.img.editor.core.ui.engine.toRGBColor
import ly.img.editor.core.ui.inject
import ly.img.editor.core.ui.register
import ly.img.engine.Color
import ly.img.engine.DesignBlock
import ly.img.engine.Engine
import ly.img.engine.FillType
import ly.img.engine.RGBAColor

@Suppress("NAME_SHADOWING")
fun EventsHandler.strokeEvents(
    engine: () -> Engine,
    block: () -> DesignBlock,
) {
    val engine by inject(engine)
    val block by inject(block)

    fun getStrokeFill(): DesignBlock? = if (engine.block.canPaintStrokeWithFill(block)) {
        engine.block.getStrokeFill(block)
    } else {
        null
    }

    fun onChangeStrokeFillStyle(type: FillType) {
        val blocks = listOf(block)
        val isText = engine.block.hasTextStroke(block)
        var changed = !engine.drawsStroke(block) && engine.writeStrokeEnabled(blocks, true)
        val strokeFill = getStrokeFill()
        val currentType = if (strokeFill == null) FillType.Color else FillType.getOrNull(engine.block.getType(strokeFill))
        val gradientStops = strokeFill?.takeIf { currentType in GRADIENT_FILL_TYPES }?.let {
            engine.block.getGradientColorStops(it, "fill/gradient/colors")
        }
        // A letter's own color paints over the block's, so a text starts from the color that its first letter draws.
        val strokeColor = (if (isText) engine.block.getTextStrokeColors(block).firstOrNull() else null)
            ?: engine.block.getStrokeColor(block)
        if (type == FillType.Color) {
            if (strokeFill != null) {
                changed = engine.writeStrokeColor(blocks, gradientStops?.firstOrNull()?.color ?: strokeColor) || changed
            }
        } else if (currentType != type) {
            // A stroke color with alpha 0 hides a stroke fill too, otherwise the gradient never shows. The block setter
            // writes it even for a text, because the text API would remove and destroy the stroke fill.
            fun RGBAColor.visible() = if (a == 0f) Color.fromRGBA(r = r, g = g, b = b, a = 1f) else this
            val blockColor = engine.block.getStrokeColor(block).toRGBColor(engine)
            if (blockColor.a == 0f) engine.block.setStrokeColor(block, blockColor.visible())
            val newFill = engine.block.createFill(type)
            engine.block.setDefaultGradient(
                newFill,
                type,
                gradientStops ?: gradientColorStopsFrom(strokeColor.toRGBColor(engine).visible()),
            )
            engine.block.setStrokeFill(block, newFill)
            strokeFill?.let { engine.block.destroy(it) }
            changed = true
        }
        if (changed) {
            engine.editor.addUndoStep()
        }
    }

    // Several selected blocks change in one list call each, so an edit is one undo step.
    fun editedBlocks() = engine.editedBlocks().ifEmpty { listOf(block) }

    register<OnChangeStrokeCornerGeometry> {
        val blocks = editedBlocks()
        if (changesAny(blocks.map(engine.block::getStrokeCornerGeometry), it.join)) {
            engine.block.setStrokeCornerGeometry(blocks, it.join)
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeStrokePosition> {
        val blocks = editedBlocks()
        if (changesAny(blocks.map(engine.block::getStrokePosition), it.position)) {
            engine.block.setStrokePosition(blocks, it.position)
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeStrokeStyle> {
        val blocks = editedBlocks()
        if (changesAny(blocks.map(engine.block::getStrokeStyle), it.style)) {
            engine.block.setStrokeStyle(blocks, it.style)
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeStrokeWidth> {
        engine.writeStrokeWidth(editedBlocks(), it.width)
    }

    register<OnChangeStrokeColor> {
        val blocks = editedBlocks()
        engine.writeStrokeEnabled(blocks, true)
        engine.writeStrokeColor(blocks, it.color.toEngineColor())
    }

    register<OnChangeStrokeFillStyle> {
        onChangeStrokeFillStyle(it.type)
    }

    // An undo can remove the stroke fill while its color picker is open, so a later edit has no fill to change.
    register<OnChangeStrokeGradientColors> {
        getStrokeFill()?.let { fill -> engine.block.setGradientColorAt(fill, it.index, it.color.toEngineColor()) }
    }

    register<OnEditStrokeGradientOnCanvas> {
        val strokeFill = getStrokeFill() ?: return@register
        editGradientOnCanvas(engine, block, strokeFill)
    }
    register<OnChangeStrokeLinearGradientParams> {
        getStrokeFill()?.let { fill -> engine.block.setGradientRotation(fill, it.rotationInDegrees) }
    }
    register<OnDisableStroke> {
        val blocks = editedBlocks()
        if (blocks.any { true in engine.strokeStates(it) } && engine.writeStrokeEnabled(blocks, false)) {
            engine.editor.addUndoStep()
        }
    }
}

private val GRADIENT_FILL_TYPES = setOf(FillType.LinearGradient, FillType.RadialGradient, FillType.ConicalGradient)
