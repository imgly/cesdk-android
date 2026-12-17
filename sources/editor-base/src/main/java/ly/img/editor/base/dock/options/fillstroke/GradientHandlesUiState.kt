package ly.img.editor.base.dock.options.fillstroke

import ly.img.editor.base.engine.HANDLES_EDIT_MODE
import ly.img.engine.DesignBlock
import ly.img.engine.Engine

/**
 * The state of the canvas handles of a gradient while the "Handles" edit mode edits it.
 *
 * @param selectedStop the index of the selected color stop, or -1 if no stop is selected.
 */
data class GradientHandlesUiState(
    val selectedStop: Int,
)

/**
 * The handle state of [gradientFill], or null when the canvas handles edit another fill or none.
 */
internal fun gradientHandlesUiState(
    engine: Engine,
    gradientFill: DesignBlock?,
): GradientHandlesUiState? {
    if (gradientFill == null || engine.editor.getEditMode() != HANDLES_EDIT_MODE) return null
    if (engine.editor.getEditHandleTarget() != gradientFill) return null
    return GradientHandlesUiState(selectedStop = engine.editor.getSelectedGradientStop())
}
