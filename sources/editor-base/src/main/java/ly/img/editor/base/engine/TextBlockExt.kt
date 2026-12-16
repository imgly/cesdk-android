package ly.img.editor.base.engine

import ly.img.engine.BlockApi
import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockType
import ly.img.engine.Font
import ly.img.engine.ListStyle
import ly.img.engine.UnstableEngineApi

/** The engine's whole-block form for a text range — and the only one that registers the caption-track sync. */
private val WHOLE_BLOCK_TEXT_RANGE = -1..-1

/** Whether [designBlock] is a caption. Its text properties live under `caption/`, never `text/`. */
internal fun BlockApi.isCaption(designBlock: DesignBlock): Boolean =
    runCatching { getType(designBlock) }.getOrNull() == DesignBlockType.Caption.key

private fun BlockApi.isText(designBlock: DesignBlock): Boolean = isValid(designBlock) && getType(designBlock) == DesignBlockType.Text.key

/** Whether [designBlock] is a text block that shares its text with other text blocks in a text chain. */
internal fun BlockApi.isInTextChain(designBlock: DesignBlock): Boolean = isText(designBlock) && getLinkedTextBlocks(designBlock).size > 1

/** Whether the text of [designBlock] continues in a next text block of its text chain. */
internal fun BlockApi.hasNextTextBlock(designBlock: DesignBlock): Boolean =
    isText(designBlock) && getLinkedTextBlocks(designBlock).last() != designBlock

/** The namespace [designBlock] keeps its text properties in: `caption/` for a caption, `text/` for everything else. */
internal fun BlockApi.textNamespace(designBlock: DesignBlock): String = if (isCaption(designBlock)) "caption/" else "text/"

internal enum class TextPathLayout { None, Curve, Artwork }

@OptIn(UnstableEngineApi::class)
internal fun BlockApi.textPathLayout(designBlock: DesignBlock): TextPathLayout = when {
    runCatching { getTextArtwork(designBlock) }.getOrNull() != null -> TextPathLayout.Artwork
    runCatching { getTextOnPath(designBlock) }.getOrNull() != null -> TextPathLayout.Curve
    else -> TextPathLayout.None
}

/** One of [designBlock]'s text properties, in the namespace that block keeps them in. */
internal fun BlockApi.textProperty(
    designBlock: DesignBlock,
    suffix: String,
): String = textNamespace(designBlock) + suffix

/**
 * The size [designBlock]'s text is laid out at.
 *
 * A run's size wins over the block property, so the property on its own reports a stale value — a caption
 * preset stamps a run and leaves the property behind, and text with mixed run sizes never matched it either.
 * Empty text has no run to read, so it falls back to the property.
 */
internal fun BlockApi.textFontSize(designBlock: DesignBlock): Float =
    runCatching { getTextFontSizes(designBlock).firstOrNull() }.getOrNull()
        ?: getFloat(designBlock, textProperty(designBlock, "fontSize"))

/**
 * Selection range when present, else the whole text. Avoids the engine's `-1, -1` default,
 * which collapses to a zero-length cursor range while editing.
 *
 * A caption is always whole-block: the engine only fans a run-level write out to the sibling captions when
 * the range is the `-1, -1` form.
 */
internal fun BlockApi.effectiveTextRange(designBlock: DesignBlock): IntRange {
    if (isCaption(designBlock)) return WHOLE_BLOCK_TEXT_RANGE
    val cursorRange = runCatching { getTextCursorRange() }.getOrNull()
    if (cursorRange != null && cursorRange.first != cursorRange.last) {
        return cursorRange
    }
    val length = runCatching { getString(designBlock, "text/text").length }.getOrDefault(0)
    return 0..length
}

/**
 * The block and the text range that a run-level text style call reads and writes. A linked text block with no selected
 * letters uses the whole text of its first linked block, so the call reaches every linked block: the
 * [effectiveTextRange] of a later linked block covers only the text that it shows. The range is explicit, because a
 * read without a range at a collapsed cursor returns the typing style, not the text.
 */
internal fun BlockApi.textStyleTarget(designBlock: DesignBlock): Pair<DesignBlock, IntRange> {
    if (isCaption(designBlock)) return designBlock to WHOLE_BLOCK_TEXT_RANGE
    val cursorRange = runCatching { getTextCursorRange() }.getOrNull()
    if ((cursorRange == null || cursorRange.first == cursorRange.last) && isInTextChain(designBlock)) {
        val first = getLinkedTextBlocks(designBlock).first()
        return first to effectiveTextRange(first)
    }
    return designBlock to effectiveTextRange(designBlock)
}

/**
 * The paragraphs of [designBlock] at the text cursor or in the selection, or `null` outside text editing. The cursor
 * belongs to the text in edit mode, so pass that block.
 */
internal fun BlockApi.textCursorParagraphIndices(designBlock: DesignBlock): List<Int>? =
    getTextCursorRange()?.let { getTextParagraphIndices(designBlock, it.first, it.last) }

/**
 * The line height of the first paragraph at the text cursor or in the selection, or of the first paragraph outside
 * text editing. A caption reads its block value, which [setTextLineHeightAtCursor] writes. A later linked block
 * that shows no text has no paragraph, and the engine refuses paragraph 0 for it, so it reads the block value too.
 */
internal fun BlockApi.textLineHeightAtCursor(designBlock: DesignBlock): Float {
    if (isCaption(designBlock)) return getFloat(designBlock, "caption/lineHeight")
    val paragraph = textCursorParagraphIndices(designBlock)?.firstOrNull()
        ?: getTextParagraphIndices(designBlock).firstOrNull()
        ?: return getFloat(designBlock, "text/lineHeight")
    return getTextLineHeight(designBlock, paragraph)
}

/**
 * Sets [lineHeight] on the paragraphs at the text cursor or in the selection while [designBlock] is edited. Outside
 * text editing it sets every paragraph, and clears the line height that a paragraph holds of its own.
 *
 * A caption keeps its block value, because only `setFloat` passes it on to the other captions of the track.
 */
internal fun BlockApi.setTextLineHeightAtCursor(
    designBlock: DesignBlock,
    lineHeight: Float,
) {
    if (isCaption(designBlock)) {
        setFloat(designBlock, "caption/lineHeight", lineHeight)
        return
    }
    val paragraphIndices = textCursorParagraphIndices(designBlock)
    if (paragraphIndices == null) {
        setTextLineHeight(designBlock, lineHeight)
        return
    }
    paragraphIndices.forEach { setTextLineHeight(designBlock, lineHeight, paragraphIndex = it) }
}

/**
 * The shared [ListStyle] across the paragraphs at the text cursor/selection, or `null` if they use
 * mixed styles.
 */
internal fun BlockApi.resolveTextListStyle(designBlock: DesignBlock): ListStyle? {
    // No cross-caption sync for list style, and reading it would go through `text/text`.
    if (isCaption(designBlock)) return ListStyle.NONE
    val paragraphIndices = runCatching {
        textCursorParagraphIndices(designBlock) ?: getTextParagraphIndices(designBlock, 0, getString(designBlock, "text/text").length)
    }.getOrNull()
    if (paragraphIndices.isNullOrEmpty()) return ListStyle.NONE
    val styles = paragraphIndices.mapNotNull { index ->
        runCatching { getTextListStyle(designBlock, index) }.getOrNull()
    }
    if (styles.isEmpty()) return ListStyle.NONE
    val first = styles.first()
    return if (styles.all { it == first }) first else null
}

/**
 * The [Font] shared across the [textStyleTarget], or `null` when the range mixes weights or styles.
 */
internal fun BlockApi.resolveTextFont(designBlock: DesignBlock): Font? {
    val (target, range) = textStyleTarget(designBlock)
    val weight = runCatching { getTextFontWeights(target, range.first, range.last) }
        .getOrNull()?.singleOrNull() ?: return null
    val style = runCatching { getTextFontStyles(target, range.first, range.last) }
        .getOrNull()?.singleOrNull() ?: return null
    val typeface = runCatching { getTypeface(designBlock) }.getOrNull() ?: return null
    return typeface.fonts.firstOrNull { it.weight == weight && it.style == style }
}
