package ly.img.editor.core.component

import ly.img.engine.DesignBlockType
import ly.img.engine.Engine

/**
 * The inspector bar buttons whose sheet edits several selected blocks with list calls. With several blocks selected
 * every other button hides, and format text hides unless every block is a text block.
 */
internal fun isShownForSeveralBlocks(
    id: EditorComponentId,
    blockTypes: List<String>,
): Boolean = when (id) {
    InspectorBar.Button.Id.layer, InspectorBar.Button.Id.fillStroke -> true
    InspectorBar.Button.Id.formatText -> blockTypes.all { it == DesignBlockType.Text.key }
    else -> false
}

/** The types of the selected blocks without the pages, or null while one block or none is selected. */
internal fun Engine.severalSelectedBlockTypes(): List<String>? {
    val selected = block.findAllSelected()
    if (selected.size < 2) return null
    return selected.map(block::getType).filter { it != DesignBlockType.Page.key }.takeIf { it.size > 1 }
}
