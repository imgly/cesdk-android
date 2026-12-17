package ly.img.editor.base.dock.options.fillstroke

import androidx.compose.ui.graphics.Color
import ly.img.editor.base.engine.TEXT_EDIT_MODE
import ly.img.editor.base.engine.abbreviation
import ly.img.editor.base.engine.drawsStroke
import ly.img.editor.base.engine.hasTextStroke
import ly.img.editor.base.engine.lengthDecimals
import ly.img.editor.base.ui.Block
import ly.img.editor.core.component.data.ConicalGradientFill
import ly.img.editor.core.component.data.GradientFill
import ly.img.editor.core.component.data.LinearGradientFill
import ly.img.editor.core.component.data.RadialGradientFill
import ly.img.editor.core.ui.engine.BlockType
import ly.img.editor.core.ui.engine.canPaintStrokeWithFill
import ly.img.editor.core.ui.engine.getStrokeColor
import ly.img.editor.core.ui.engine.getStrokeGradientFill
import ly.img.editor.core.ui.engine.toComposeColor
import ly.img.editor.core.ui.engine.toRGBColor
import ly.img.engine.DesignBlock
import ly.img.engine.Engine
import ly.img.engine.FillType
import ly.img.engine.StrokeCornerGeometry
import ly.img.engine.StrokePosition
import ly.img.engine.StrokeStyle

data class StrokeUiState(
    val colorPalette: List<Color>,
    val isStrokeEnabled: Boolean,
    val strokeColor: Color,
    // Whether a gradient can paint the stroke, so the stroke offers the fill types.
    val supportFillTypes: Boolean,
    // The type of the stroke paint, or null when the stroke is disabled.
    val fillType: FillType?,
    // The gradient that paints the stroke, or null when the stroke color paints it.
    val gradientFill: GradientFill?,
    // Set while the canvas handles edit the gradient that paints the stroke.
    val gradientHandles: GradientHandlesUiState? = null,
    // The width in the scene's design unit.
    val strokeWidth: Float,
    // The block's longer side, or the width when that is larger, so a loaded width is not cut to fit.
    val strokeWidthMax: Float,
    val strokeWidthUnit: String,
    val strokeWidthDecimals: Int?,
    val strokeStyle: StrokeStyle,
    val isStrokePositionEnabled: Boolean,
    val isStrokeJointEnabled: Boolean = true,
    // Position and Join pickers don't apply to a 1-D primitive.
    val showPositionAndJoin: Boolean,
    val strokePosition: StrokePosition,
    val strokeJoin: StrokeCornerGeometry,
) {
    /**
     * The properties that the edited blocks hold different values of. Kept out of the constructor so the public class
     * keeps its shape, so [equals] and [copy] ignore it: a state for a changed selection comes from [createStrokeUiState].
     */
    internal var mixedProperties: Set<StrokeProperty> = emptySet()
        private set

    internal fun withMixedProperties(properties: Set<StrokeProperty>) = copy().also { it.mixedProperties = properties }
}

internal enum class StrokeProperty { Enabled, Color, Width, Style, Position, Join }

/**
 * The stroke section of [block]. With several [editedBlocks], each value is the first block's and [StrokeUiState.mixedProperties]
 * names the ones the blocks differ in. No list call sets a stroke fill, so several blocks offer the stroke color only.
 * A text or a caption shows the stroke that its letters draw: of the selection while the text is edited.
 */
internal fun createStrokeUiState(
    block: Block,
    engine: Engine,
    colorPalette: List<Color>,
    editedBlocks: List<DesignBlock> = listOf(block.designBlock),
): StrokeUiState {
    val state = createSingleStrokeUiState(block, engine, colorPalette)
    if (editedBlocks.size < 2) return state
    // A text whose letters differ counts as mixed too.
    val mixed = mapOf(
        StrokeProperty.Enabled to "stroke/enabled",
        StrokeProperty.Color to "stroke/color",
        StrokeProperty.Width to "stroke/width",
        StrokeProperty.Style to "stroke/style",
        StrokeProperty.Position to "stroke/position",
        StrokeProperty.Join to "stroke/cornerGeometry",
    ).filterValues { !engine.block.hasSameValue(editedBlocks, it) }.keys
    val isEnabledMixed = StrokeProperty.Enabled in mixed
    return state.copy(
        // A mixed enabled state shows the stroke controls, so a pick turns the stroke on for every block. A text shows
        // its stroke on only when every letter draws one, so a selection with a text shows a mixed state off.
        isStrokeEnabled = if (editedBlocks.any(engine.block::hasTextStroke)) {
            state.isStrokeEnabled && !isEnabledMixed
        } else {
            state.isStrokeEnabled || isEnabledMixed
        },
        supportFillTypes = false,
        fillType = FillType.Color,
        gradientFill = null,
    ).withMixedProperties(mixed)
}

private fun createSingleStrokeUiState(
    block: Block,
    engine: Engine,
    colorPalette: List<Color>,
): StrokeUiState {
    val designBlock = block.designBlock
    val isEnabled = engine.drawsStroke(designBlock)
    val isText = engine.block.hasTextStroke(designBlock)
    val textColors = if (isText) engine.block.getTextStrokeColors(designBlock) else emptyList()
    val isLineOrigin = engine.block.isLineOrigin(designBlock)
    // A letter has a solid stroke color only, and a stroke fill paints the whole text, so selected letters offer no stroke fill.
    val editsLetters = block.type == BlockType.Text && engine.editor.getEditMode() == TEXT_EDIT_MODE
    val gradientFill = if (editsLetters) null else engine.getStrokeGradientFill(designBlock)
    val fillType = when (gradientFill) {
        is LinearGradientFill -> FillType.LinearGradient
        is RadialGradientFill -> FillType.RadialGradient
        is ConicalGradientFill -> FillType.ConicalGradient
        else -> FillType.Color
    }
    val strokeWidth = (if (isText) engine.block.getTextStrokeWidths(designBlock).firstOrNull() else null)
        ?: engine.block.getStrokeWidth(designBlock)
    val designUnit = engine.scene.getDesignUnit()
    return StrokeUiState(
        colorPalette = colorPalette,
        isStrokeEnabled = isEnabled,
        strokeColor = textColors.firstOrNull()?.toRGBColor(engine)?.toComposeColor()
            ?: checkNotNull(engine.getStrokeColor(designBlock)),
        supportFillTypes = !editsLetters && engine.block.canPaintStrokeWithFill(designBlock),
        fillType = fillType.takeIf { isEnabled },
        gradientFill = gradientFill,
        gradientHandles = gradientHandlesUiState(
            engine = engine,
            gradientFill = if (engine.block.canPaintStrokeWithFill(designBlock)) engine.block.getStrokeFill(designBlock) else null,
        ),
        strokeWidth = strokeWidth,
        strokeWidthMax = maxOf(
            engine.block.getFrameWidth(designBlock),
            engine.block.getFrameHeight(designBlock),
            strokeWidth,
        ),
        strokeWidthUnit = designUnit.abbreviation,
        strokeWidthDecimals = designUnit.lengthDecimals,
        strokeStyle = engine.block.getStrokeStyle(designBlock),
        isStrokePositionEnabled = block.type != BlockType.Text &&
            block.type != BlockType.Caption &&
            block.type != BlockType.Page,
        isStrokeJointEnabled = block.type != BlockType.Page,
        showPositionAndJoin = !isLineOrigin,
        strokePosition = engine.block.getStrokePosition(designBlock),
        strokeJoin = engine.block.getStrokeCornerGeometry(designBlock),
    ).withMixedProperties(if (textColors.size > 1) setOf(StrokeProperty.Color) else emptySet())
}
