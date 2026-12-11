package ly.img.editor.base.engine

import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockType
import ly.img.engine.Engine

/**
 * The blocks that an inspector control edits. With several blocks selected it leaves out the pages, which the scene
 * selects on creation, so an edit of the selected elements does not change their page.
 */
internal fun editedBlocks(
    selected: List<DesignBlock>,
    isPage: (DesignBlock) -> Boolean,
): List<DesignBlock> = if (selected.size < 2) selected else selected.filterNot(isPage)

internal fun Engine.editedBlocks(): List<DesignBlock> = editedBlocks(block.findAllSelected()) {
    block.getType(it) == DesignBlockType.Page.key
}

/** The value that every block holds, or null when the blocks differ or there are none. */
internal fun <T> sharedValue(values: List<T>): T? = values.firstOrNull()?.takeIf { first -> values.all { it == first } }

/** Whether a list write of [value] changes a block: any block holds another value. */
internal fun <T> changesAny(
    values: List<T>,
    value: T,
): Boolean = values.any { it != value }

/**
 * The text blocks that a format control edits: [editedBlocks] while every one is a text block, otherwise [block]
 * alone, since a list call that meets a block without the property changes no block.
 */
internal fun Engine.editedTextBlocks(block: DesignBlock): List<DesignBlock> = editedTextBlocks(block, editedBlocks()) {
    this.block.getType(it) == DesignBlockType.Text.key
}

internal fun editedTextBlocks(
    block: DesignBlock,
    editedBlocks: List<DesignBlock>,
    isText: (DesignBlock) -> Boolean,
): List<DesignBlock> = editedBlocks.takeIf { it.size > 1 && it.all(isText) } ?: listOf(block)
