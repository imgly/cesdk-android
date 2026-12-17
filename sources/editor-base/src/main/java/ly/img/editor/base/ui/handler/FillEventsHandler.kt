package ly.img.editor.base.ui.handler

import androidx.compose.ui.graphics.Color
import ly.img.editor.base.engine.gradientColorStopsFrom
import ly.img.editor.base.engine.isCaption
import ly.img.editor.base.engine.setConicalGradientFill
import ly.img.editor.base.engine.setConicalGradientRotation
import ly.img.editor.base.engine.setDefaultGradient
import ly.img.editor.base.engine.setFillType
import ly.img.editor.base.engine.setGradientColorAt
import ly.img.editor.base.engine.setLinearGradientRotation
import ly.img.editor.base.engine.setRadialGradientFill
import ly.img.editor.base.engine.textStyleTarget
import ly.img.editor.base.engine.toEngineColor
import ly.img.editor.base.ui.BlockEvent.OnChangeConicalGradientParams
import ly.img.editor.base.ui.BlockEvent.OnChangeFillColor
import ly.img.editor.base.ui.BlockEvent.OnChangeFillStyle
import ly.img.editor.base.ui.BlockEvent.OnChangeGradientFillColors
import ly.img.editor.base.ui.BlockEvent.OnChangeLinearGradientParams
import ly.img.editor.base.ui.BlockEvent.OnChangeRadialGradientParams
import ly.img.editor.base.ui.BlockEvent.OnDisableFill
import ly.img.editor.base.ui.BlockEvent.OnEditFillGradientOnCanvas
import ly.img.editor.base.ui.BlockEvent.OnEnableFill
import ly.img.editor.base.ui.BlockEvent.OnRemoveSelectedGradientStop
import ly.img.editor.base.ui.BlockEvent.OnSelectGradientStop
import ly.img.editor.core.ui.EventsHandler
import ly.img.editor.core.ui.engine.getFillType
import ly.img.editor.core.ui.engine.toRGBColor
import ly.img.editor.core.ui.inject
import ly.img.editor.core.ui.register
import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockType
import ly.img.engine.Engine
import ly.img.engine.FillType
import ly.img.engine.GradientColorStop

@Suppress("NAME_SHADOWING")
fun EventsHandler.blockFillEvents(
    engine: () -> Engine,
    block: () -> DesignBlock,
) {
    val engine by inject(engine)
    val block by inject(block)

    fun enableFillIfDisabled() {
        if (!engine.block.isFillEnabled(block)) {
            engine.block.setFillEnabled(block, true)
        }
    }

    fun isTextLike() = engine.block.isCaption(block) || DesignBlockType.getOrNull(engine.block.getType(block)) == DesignBlockType.Text

    fun onChangeFillStyle(type: FillType) {
        enableFillIfDisabled()
        val isTextLike = isTextLike()

        val currentFillType = engine.block.getFillType(block)
        if (currentFillType == type) return

        val colorStops = when (currentFillType) {
            // Text keeps its colour in the runs, not in the solid fill.
            FillType.Color -> gradientColorStopsFrom(
                if (isTextLike) {
                    // An empty text has no colours, so it starts from transparent black as on the web.
                    engine.block.getTextColors(block).firstOrNull()?.toRGBColor(engine) ?: Color.Transparent.toEngineColor()
                } else {
                    engine.block.getFillSolidColor(block)
                },
            )

            FillType.LinearGradient,
            FillType.RadialGradient,
            FillType.ConicalGradient,
            -> {
                engine.block.getGradientColorStops(
                    engine.block.getFill(block)!!,
                    "fill/gradient/colors",
                )
            }

            else -> {
                listOf(
                    GradientColorStop(0f, Color.White.toEngineColor()),
                    GradientColorStop(1f, Color.Black.toEngineColor()),
                )
            }
        }

        when (type) {
            FillType.Color -> {
                val color = colorStops.firstOrNull()?.color?.toRGBColor(engine) ?: Color.Black.toEngineColor()
                engine.block.setFillType(block, FillType.Color)
                if (isTextLike) {
                    engine.block.setTextColor(block, color)
                } else {
                    engine.block.setFillSolidColor(block, color)
                }
            }
            FillType.LinearGradient,
            FillType.RadialGradient,
            FillType.ConicalGradient,
            -> engine.block.setDefaultGradient(engine.block.setFillType(block, type), type, colorStops)

            else -> throw UnsupportedOperationException("Fill type not supported")
        }

        engine.editor.addUndoStep()
    }

    register<OnChangeFillColor> {
        enableFillIfDisabled()
        engine.block.setFillType(block, FillType.Color)
        if (isTextLike()) {
            val (target, range) = engine.block.textStyleTarget(block)
            engine.block.setTextColor(target, it.color.toEngineColor(), range.first, range.last)
        } else {
            engine.block.setFillSolidColor(block, it.color.toEngineColor())
        }
    }

    register<OnChangeGradientFillColors> {
        enableFillIfDisabled()
        val fillType = engine.block.getFillType(block)
        if (fillType == FillType.ConicalGradient ||
            fillType == FillType.LinearGradient ||
            fillType == FillType.RadialGradient
        ) {
            engine.block.setGradientColorAt(engine.block.getFill(block)!!, it.index, it.color.toEngineColor())
        } else {
            throw UnsupportedOperationException("Fill type is not a gradient fill")
        }
    }
    register<OnChangeLinearGradientParams> {
        // The angle ruler of a conical gradient turns it around its center, so its type stays.
        if (engine.block.getFillType(block) == FillType.ConicalGradient) {
            engine.block.setConicalGradientRotation(engine.block.getFill(block)!!, it.rotationInDegrees)
        } else {
            engine.block.setLinearGradientRotation(engine.block.setFillType(block, FillType.LinearGradient), it.rotationInDegrees)
        }
    }
    register<OnChangeRadialGradientParams> {
        engine.block.setRadialGradientFill(block, it.centerX, it.centerY, it.radius)
    }
    register<OnChangeConicalGradientParams> {
        engine.block.setConicalGradientFill(block, it.centerX, it.centerY)
    }
    register<OnDisableFill> {
        if (engine.block.isFillEnabled(block)) {
            engine.block.setFillEnabled(block, false)
            engine.editor.addUndoStep()
        }
    }
    register<OnEnableFill> {
        if (!engine.block.isFillEnabled(block)) {
            engine.block.setFillEnabled(block, true)
            engine.editor.addUndoStep()
        }
    }
    register<OnChangeFillStyle> {
        onChangeFillStyle(it.type)
    }
    register<OnEditFillGradientOnCanvas> {
        val fill = engine.block.getFill(block) ?: return@register
        editGradientOnCanvas(engine, block, fill)
    }
    register<OnSelectGradientStop> {
        engine.editor.setSelectedGradientStop(it.index)
    }
    // The engine adds the undo step of the removal.
    register<OnRemoveSelectedGradientStop> {
        engine.editor.removeSelectedGradientStop()
    }
}

/**
 * Shows the canvas handles of [gradientFill], the fill or stroke fill of [block]. The engine edits only a part of the
 * single selected block, so [block] becomes the selection first.
 */
internal fun editGradientOnCanvas(
    engine: Engine,
    block: DesignBlock,
    gradientFill: DesignBlock,
) {
    if (engine.block.findAllSelected() != listOf(block)) {
        engine.block.select(block)
    }
    engine.editor.setEditHandleTarget(gradientFill)
}
