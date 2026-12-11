package ly.img.editor.base.components

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color
import ly.img.editor.base.engine.TextPathLayout
import ly.img.editor.base.engine.isCaption
import ly.img.editor.base.engine.resolveTextListStyle
import ly.img.editor.base.engine.textPathLayout
import ly.img.editor.base.engine.textStyleTarget
import ly.img.editor.core.ui.engine.Scope
import ly.img.editor.core.ui.engine.toComposeColor
import ly.img.editor.core.ui.engine.toRGBColor
import ly.img.engine.DesignBlock
import ly.img.engine.Engine
import ly.img.engine.FontStyle
import ly.img.engine.FontWeight
import ly.img.engine.ListStyle
import ly.img.engine.ScriptStyle
import ly.img.engine.TextCase
import ly.img.engine.TextDecorationLine

sealed interface EditingTextCardUiState {
    /**
     * For when the [DesignBlock] disallows character formatting via the "text/character" scope.
     */
    @Stable
    data object Disabled : EditingTextCardUiState

    @Stable
    data class Formatting(
        val isBold: Boolean,
        val isItalic: Boolean,
        val isUnderline: Boolean,
        val isStrikethrough: Boolean,
        val canToggleBold: Boolean,
        val canToggleItalic: Boolean,
        val listStyle: ListStyle?,
        val isTextOnPath: Boolean,
        // The first case in the queried range. The row marks it active and
        // re-applying it is a no-op, so a mixed range can always be normalised in one tap.
        val casing: TextCase,
        // The first script style in the queried range, for the same reason as [casing].
        val scriptStyle: ScriptStyle,
        val textColors: List<Color>,
        // The highlight colors in the queried range, or none unless every character has its highlight on.
        val highlightColors: List<Color>,
        val canHighlight: Boolean,
    ) : EditingTextCardUiState
}

internal fun createEditingTextCardUiState(
    designBlock: DesignBlock,
    engine: Engine,
): EditingTextCardUiState {
    val canFormat = runCatching {
        engine.block.isAllowedByScope(designBlock, "text/character")
    }.getOrDefault(false)
    if (!canFormat) return EditingTextCardUiState.Disabled
    // Formatting a caption here would style the selection locally but sync the whole block to its siblings.
    if (engine.block.isCaption(designBlock)) return EditingTextCardUiState.Disabled
    val typeface = runCatching { engine.block.getTypeface(designBlock) }.getOrNull()

    val (target, range) = engine.block.textStyleTarget(designBlock)
    val from = range.first
    val to = range.last

    val textColors = runCatching {
        engine.block.getTextColors(target, from, to).map { it.toRGBColor(engine).toComposeColor() }
    }.getOrDefault(emptyList()).ifEmpty { listOf(Color.Black) }

    val highlightColors = runCatching {
        if (engine.block.getTextBackgroundColorEnabled(target, from, to) == listOf(true)) {
            engine.block.getTextBackgroundColors(target, from, to).map { it.toRGBColor(engine).toComposeColor() }
        } else {
            emptyList()
        }
    }.getOrDefault(emptyList())

    val weights = runCatching {
        engine.block.getTextFontWeights(target, from, to)
    }.getOrDefault(emptyList())
    val styles = runCatching {
        engine.block.getTextFontStyles(target, from, to)
    }.getOrDefault(emptyList())
    val decorations = runCatching {
        engine.block.getTextDecorations(target, from, to)
    }.getOrDefault(emptyList())
    val cases = runCatching {
        engine.block.getTextCases(target, from, to)
    }.getOrDefault(emptyList())
    val scriptStyles = runCatching {
        engine.block.getTextScriptStyles(target, from, to)
    }.getOrDefault(emptyList())

    return EditingTextCardUiState.Formatting(
        isBold = typeface != null && weights.isNotEmpty() && weights.all { it == FontWeight.BOLD },
        isItalic = typeface != null && styles.isNotEmpty() && styles.all { it == FontStyle.ITALIC },
        isUnderline = decorations.isNotEmpty() &&
            decorations.all { it.lines.contains(TextDecorationLine.UNDERLINE) },
        isStrikethrough = decorations.isNotEmpty() &&
            decorations.all { it.lines.contains(TextDecorationLine.STRIKETHROUGH) },
        canToggleBold = typeface != null &&
            runCatching {
                engine.block.canToggleBoldFont(target, from, to)
            }.getOrDefault(false),
        canToggleItalic = typeface != null &&
            runCatching {
                engine.block.canToggleItalicFont(target, from, to)
            }.getOrDefault(false),
        listStyle = engine.block.resolveTextListStyle(designBlock),
        isTextOnPath = engine.block.textPathLayout(designBlock) != TextPathLayout.None,
        casing = cases.firstOrNull() ?: TextCase.NORMAL,
        scriptStyle = scriptStyles.firstOrNull() ?: ScriptStyle.NORMAL,
        textColors = textColors,
        highlightColors = highlightColors,
        canHighlight = runCatching { engine.block.isAllowedByScope(designBlock, Scope.FillChange) }.getOrDefault(false),
    )
}
