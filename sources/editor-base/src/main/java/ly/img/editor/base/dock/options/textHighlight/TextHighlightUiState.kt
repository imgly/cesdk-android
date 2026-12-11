package ly.img.editor.base.dock.options.textHighlight

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import ly.img.editor.base.engine.textStyleTarget
import ly.img.editor.core.ui.engine.toComposeColor
import ly.img.editor.core.ui.engine.toRGBColor
import ly.img.engine.DesignBlock
import ly.img.engine.Engine

@Immutable
data class TextHighlightUiState(
    /**
     * The ordered unique highlight colors of the selected text, or of the whole text, also of characters whose highlight is
     * off. Text without one is fully transparent.
     */
    val colors: List<Color>,
    /** Whether every character of the selected text, or of the whole text, has its highlight on. */
    val enabled: Boolean,
    /** Whether only some characters of the selected text, or of the whole text, have their highlight on. */
    val partlyEnabled: Boolean,
    val colorPalette: List<Color>,
) {
    companion object {
        fun create(
            designBlock: DesignBlock,
            engine: Engine,
            colorPalette: List<Color>,
        ): TextHighlightUiState {
            val (target, range) = engine.block.textStyleTarget(designBlock)
            val colors = runCatching {
                engine.block.getTextBackgroundColors(target, range.first, range.last)
                    .map { it.toRGBColor(engine).toComposeColor() }
            }.getOrDefault(emptyList())
            val enabled = runCatching {
                engine.block.getTextBackgroundColorEnabled(target, range.first, range.last)
            }.getOrDefault(emptyList())
            return TextHighlightUiState(
                colors = colors,
                enabled = enabled == listOf(true),
                partlyEnabled = enabled.size > 1,
                colorPalette = colorPalette.take(6),
            )
        }
    }
}
