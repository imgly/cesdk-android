package ly.img.editor.base.engine

import ly.img.editor.core.ui.engine.canPaintStrokeWithFill
import ly.img.engine.BlockApi
import ly.img.engine.Color
import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockType
import ly.img.engine.Engine

/**
 * Whether [designBlock] is a text or a caption. Its letters can hold a stroke of their own, so the text stroke API reads
 * and writes its stroke.
 */
internal fun BlockApi.hasTextStroke(designBlock: DesignBlock): Boolean {
    val type = runCatching { getType(designBlock) }.getOrNull()
    return type == DesignBlockType.Text.key || type == DesignBlockType.Caption.key
}

/**
 * The stroke states that [designBlock] draws. For a text or a caption, the states of its letters: of the selection while
 * the text is edited, of the whole text otherwise.
 */
internal fun Engine.strokeStates(designBlock: DesignBlock): List<Boolean> {
    val blockState = listOf(block.isStrokeEnabled(designBlock))
    if (!block.hasTextStroke(designBlock)) return blockState
    return block.getTextStrokeEnabled(designBlock).ifEmpty { blockState }
}

/** Whether [designBlock] draws a stroke, on every letter for a text or a caption. See [strokeStates]. */
internal fun Engine.drawsStroke(designBlock: DesignBlock): Boolean = strokeStates(designBlock).all { it }

/** Removes the fill that paints the stroke of [designBlock], so that its stroke color paints it again. */
internal fun Engine.clearStrokeFill(designBlock: DesignBlock) {
    if (!block.canPaintStrokeWithFill(designBlock)) return
    val strokeFill = block.getStrokeFill(designBlock) ?: return
    block.setStrokeFill(designBlock, null)
    block.destroy(strokeFill)
}

/** Turns the stroke of [blocks] on or off. See [writeStroke]. */
internal fun Engine.writeStrokeEnabled(
    blocks: List<DesignBlock>,
    enabled: Boolean,
): Boolean = writeStroke(
    blocks = blocks,
    property = "stroke/enabled",
    writeText = { block.setTextStrokeEnabled(it, enabled) },
    writeTexts = { block.setTextStrokeEnabled(it, enabled) },
    writeOthers = { block.setStrokeEnabled(it, enabled) },
)

/**
 * Paints the stroke of [blocks] in a solid [color]. See [writeStroke]. The engine removes the stroke fill of a text when
 * the color covers the whole text. Another block loses its stroke fill here, because a stroke fill paints over the color.
 */
internal fun Engine.writeStrokeColor(
    blocks: List<DesignBlock>,
    color: Color,
): Boolean = writeStroke(
    blocks = blocks,
    property = "stroke/color",
    writeText = { block.setTextStrokeColor(it, color) },
    writeTexts = { block.setTextStrokeColor(it, color) },
    writeOthers = { others ->
        others.forEach { clearStrokeFill(it) }
        block.setStrokeColor(others, color)
    },
)

/** Sets the stroke width of [blocks]. See [writeStroke]. */
internal fun Engine.writeStrokeWidth(
    blocks: List<DesignBlock>,
    width: Float,
): Boolean = writeStroke(
    blocks = blocks,
    property = "stroke/width",
    writeText = { block.setTextStrokeWidth(it, width) },
    writeTexts = { block.setTextStrokeWidth(it, width) },
    writeOthers = { block.setStrokeWidth(it, width) },
)

/**
 * Writes the stroke [property] of [blocks]. A text or a caption takes the text stroke API, which also clears the value
 * that its letters hold: [writeText] for one text, with no range, so that the engine writes the selection while the text
 * is edited, and [writeTexts] for several. The other blocks take [writeOthers]. A block that the write cannot take, such
 * as one whose property is bound to a variable, keeps its value, otherwise the list calls change no block and throw.
 *
 * @return whether a block was written.
 */
private inline fun Engine.writeStroke(
    blocks: List<DesignBlock>,
    property: String,
    writeText: (DesignBlock) -> Unit,
    writeTexts: (List<DesignBlock>) -> Unit,
    writeOthers: (List<DesignBlock>) -> Unit,
): Boolean {
    val (texts, others) = block.findBlocksWithProperty(blocks, property).partition { block.hasTextStroke(it) }
    when (texts.size) {
        0 -> Unit
        1 -> writeText(texts.single())
        else -> writeTexts(texts)
    }
    if (others.isNotEmpty()) writeOthers(others)
    return texts.isNotEmpty() || others.isNotEmpty()
}
