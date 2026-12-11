package ly.img.editor.base.dock.options.format

import ly.img.editor.base.engine.TextPathLayout
import ly.img.editor.base.engine.editedTextBlocks
import ly.img.editor.base.engine.hasNextTextBlock
import ly.img.editor.base.engine.isCaption
import ly.img.editor.base.engine.isInTextChain
import ly.img.editor.base.engine.resolveTextFont
import ly.img.editor.base.engine.resolveTextListStyle
import ly.img.editor.base.engine.sharedValue
import ly.img.editor.base.engine.textFontSize
import ly.img.editor.base.engine.textLineHeightAtCursor
import ly.img.editor.base.engine.textNamespace
import ly.img.editor.base.engine.textPathLayout
import ly.img.editor.base.engine.textStyleTarget
import ly.img.editor.core.library.LibraryCategory
import ly.img.editor.core.ui.engine.Scope
import ly.img.editor.core.ui.library.TypefaceLibraryCategory
import ly.img.editor.core.ui.library.data.font.FontData
import ly.img.engine.DesignBlock
import ly.img.engine.Engine
import ly.img.engine.FontStyle
import ly.img.engine.FontUnit
import ly.img.engine.FontWeight
import ly.img.engine.HorizontalAlignment
import ly.img.engine.ListStyle
import ly.img.engine.ScriptStyle
import ly.img.engine.SizeMode
import ly.img.engine.TextCase
import ly.img.engine.TextDecorationLine

data class FormatUiState(
    val libraryCategory: LibraryCategory,
    val fontFamily: String,
    val fontFamilyWeight: FontWeight?,
    val fontFamilyStyle: FontStyle?,
    val canToggleBold: Boolean,
    val canToggleItalic: Boolean,
    val isBold: Boolean,
    val isItalic: Boolean,
    val isUnderline: Boolean,
    val isStrikethrough: Boolean,
    val casing: TextCase,
    val listStyle: ListStyle?,
    val scriptStyle: ScriptStyle,
    val horizontalAlignment: HorizontalAlignment,
    val effectiveHorizontalAlignment: HorizontalAlignment,
    val verticalAlignment: VerticalAlignment,
    val fontSize: Float,
    // The unit in which `fontSize` (read via getFloat("<namespace>fontSize")) is expressed. Driven by the
    // scene's `fontSizeUnit` and used to label the UI and choose an appropriate slider range.
    val fontSizeUnit: FontUnit,
    // The font size control's range in `fontSizeUnit`, narrowed by `text/minFontSize` and `text/maxFontSize`.
    val fontSizeRange: ClosedFloatingPointRange<Float>,
    // The typeface names the block accepts. Empty allows every typeface.
    val allowedTypefaces: List<String>,
    val letterSpacing: Float,
    // A factor, 1 is the font's own width. The first scale of the range when it holds several.
    val horizontalScale: Float = 1f,
    val paragraphSpacing: Float,
    val lineHeight: Float,
    // On while the line height is bound to a variable. The engine then refuses a write, so the sheet turns the stepper off.
    val isLineHeightBound: Boolean = false,
    val overflow: TextOverflowUi,
    val hasOverflowOption: Boolean,
    val isTextOnPath: Boolean,
    val sizeMode: SizeModeUi,
    val isArrangeResizeAllowed: Boolean,
    val availableWeights: List<FontData>,
    val subFamily: String,
    val isSubFamilyMixed: Boolean,
    // Captions reuse this sheet, minus the controls the engine cannot sync and the ones a preset owns.
    val isCaption: Boolean,
    // On while `text/hyphens` is Auto. None and Manual both show Off.
    val isHyphenationOn: Boolean = false,
    val languageTag: String = "",
    // Empty while hyphenation is off, so the sheet reads the dictionary list only when it shows the picker.
    val hyphenationLanguages: List<String> = emptyList(),
    // On while the engine fits the font size to the frame. The sheet then shows "Auto" in place of the size.
    val isAutomaticFontSizeEnabled: Boolean = false,
    // The engine refuses automatic font size on every frame of a text chain.
    val isInTextChain: Boolean = false,
    // The engine refuses Auto height, and clipping off, while the text continues in a next frame.
    val hasNextTextBlock: Boolean = false,
    // Captions and text on a path have no vertical layout, so the sheet hides the row for them.
    val writingMode: WritingMode = WritingMode.Horizontal,
    val wrapStyle: WrapStyle = WrapStyle.Auto,
) {
    /**
     * Set while several text blocks are edited, so the sheet shows only the controls that a list call sets. Kept out
     * of the constructor so the public class keeps its shape, so [equals] and [copy] ignore it.
     */
    internal var multiSelection: FormatMultiSelection? = null
        private set

    // Extra lines beyond the authored baselines use the shaped line spacing. Artwork also keeps the block's size modes.
    internal var hasAuthoredBaselines: Boolean = false
        private set

    internal fun withAuthoredBaselines(hasAuthoredBaselines: Boolean) = apply {
        this.hasAuthoredBaselines = hasAuthoredBaselines
    }

    internal fun withMultiSelection(multiSelection: FormatMultiSelection?) = copy()
        .withAuthoredBaselines(hasAuthoredBaselines)
        .also { it.multiSelection = multiSelection }
}

/** Which values the edited text blocks differ in. */
internal data class FormatMultiSelection(
    val isFontFamilyMixed: Boolean,
    val isFontSizeMixed: Boolean,
    val isHorizontalAlignmentMixed: Boolean,
)

/**
 * The format sheet of [designBlock]. With several text blocks in [editedBlocks], bold, italic, underline and
 * strikethrough show as on only when every block has them, and [FormatUiState.multiSelection] names the mixed values.
 */
internal fun createFormatUiState(
    designBlock: DesignBlock,
    engine: Engine,
    editedBlocks: List<DesignBlock> = engine.editedTextBlocks(designBlock),
): FormatUiState {
    val state = createSingleFormatUiState(designBlock, engine)
    if (editedBlocks.size < 2) return state
    val others = editedBlocks.map { createSingleFormatUiState(it, engine) }
    return state.copy(
        canToggleBold = others.all { it.canToggleBold },
        canToggleItalic = others.all { it.canToggleItalic },
        isBold = others.all { it.isBold },
        isItalic = others.all { it.isItalic },
        isUnderline = others.all { it.isUnderline },
        isStrikethrough = others.all { it.isStrikethrough },
        isTextOnPath = others.any { it.isTextOnPath },
    ).withAuthoredBaselines(others.any { it.hasAuthoredBaselines }).withMultiSelection(
        FormatMultiSelection(
            isFontFamilyMixed = sharedValue(others.map { it.fontFamily }) == null,
            isFontSizeMixed = !engine.block.hasSameValue(editedBlocks, "text/fontSize"),
            isHorizontalAlignmentMixed = sharedValue(others.map { it.horizontalAlignment }) == null,
        ),
    )
}

private fun createSingleFormatUiState(
    designBlock: DesignBlock,
    engine: Engine,
): FormatUiState {
    val typeface = runCatching { engine.block.getTypeface(designBlock) }.getOrNull()
    val namespace = engine.block.textNamespace(designBlock)
    val pathLayout = engine.block.textPathLayout(designBlock)
    val sizeMode = engine.block.getHeightMode(designBlock).takeUnless {
        pathLayout == TextPathLayout.Artwork && engine.block.getString(designBlock, "text/designPreset").isNotEmpty()
    }

    val currentFont = typeface?.let { engine.block.resolveTextFont(designBlock) }
    val (styleBlock, styleRange) = engine.block.textStyleTarget(designBlock)

    return FormatUiState(
        libraryCategory = TypefaceLibraryCategory,
        fontFamily = typeface?.name ?: "Default",
        canToggleBold = typeface?.let {
            engine.block.canToggleBoldFont(styleBlock)
        } ?: false,
        canToggleItalic = typeface?.let {
            engine.block.canToggleItalicFont(styleBlock)
        } ?: false,
        isBold = typeface?.let {
            val weights = engine.block.getTextFontWeights(styleBlock)
            weights.isNotEmpty() && weights.all { weight -> weight == FontWeight.BOLD }
        } ?: false,
        isItalic = typeface?.let {
            val styles = engine.block.getTextFontStyles(styleBlock)
            styles.isNotEmpty() && styles.all { style -> style == FontStyle.ITALIC }
        } ?: false,
        isUnderline = runCatching {
            val decorations = engine.block.getTextDecorations(styleBlock)
            decorations.isNotEmpty() && decorations.all { it.lines.contains(TextDecorationLine.UNDERLINE) }
        }.getOrDefault(false),
        isStrikethrough = runCatching {
            val decorations = engine.block.getTextDecorations(styleBlock)
            decorations.isNotEmpty() && decorations.all { it.lines.contains(TextDecorationLine.STRIKETHROUGH) }
        }.getOrDefault(false),
        horizontalAlignment = HorizontalAlignment.valueOf(
            engine.block.getEnum(designBlock, "${namespace}horizontalAlignment"),
        ),
        effectiveHorizontalAlignment = engine.block.getTextEffectiveHorizontalAlignment(designBlock),
        verticalAlignment = VerticalAlignment.valueOf(
            engine.block.getEnum(designBlock, "${namespace}verticalAlignment"),
        ),
        fontSize = engine.block.textFontSize(designBlock),
        fontSizeUnit = engine.scene.getFontSizeUnit(),
        fontSizeRange = fontSizeRange(engine),
        allowedTypefaces = runCatching { engine.block.getTextAllowedTypefaces(designBlock) }.getOrDefault(emptyList()),
        letterSpacing = engine.block.getFloat(designBlock, "${namespace}letterSpacing"),
        lineHeight = engine.block.textLineHeightAtCursor(designBlock),
        isLineHeightBound = engine.block.getVariableBinding(designBlock, "${namespace}lineHeight") != null,
        horizontalScale = engine.block.getTextHorizontalScales(styleBlock, styleRange.first, styleRange.last).firstOrNull() ?: 1f,
        sizeMode = when (sizeMode) {
            SizeMode.ABSOLUTE -> SizeModeUi.ABSOLUTE
            SizeMode.AUTO ->
                when (engine.block.getWidthMode(designBlock)) {
                    SizeMode.AUTO -> SizeModeUi.AUTO_SIZE
                    SizeMode.ABSOLUTE -> SizeModeUi.AUTO_HEIGHT
                    SizeMode.PERCENT -> SizeModeUi.UNKNOWN
                }

            SizeMode.PERCENT, null -> SizeModeUi.UNKNOWN
        },
        hasOverflowOption = sizeMode == SizeMode.ABSOLUTE,
        overflow = when {
            !engine.block.getBoolean(designBlock, "${namespace}clipLinesOutsideOfFrame") -> TextOverflowUi.SHOW
            engine.block.getBoolean(designBlock, "${namespace}ellipsizeOverflow") -> TextOverflowUi.ELLIPSIS
            else -> TextOverflowUi.CLIP
        },
        isTextOnPath = pathLayout != TextPathLayout.None,
        isArrangeResizeAllowed = engine.block.isAllowedByScope(designBlock, Scope.LayerResize),
        casing = engine.block.getTextCases(styleBlock, styleRange.first, styleRange.last).firstOrNull() ?: TextCase.NORMAL,
        listStyle = engine.block.resolveTextListStyle(designBlock),
        scriptStyle = engine.block.getTextScriptStyles(styleBlock, styleRange.first, styleRange.last).firstOrNull()
            ?: ScriptStyle.NORMAL,
        paragraphSpacing = engine.block.getFloat(designBlock, "${namespace}paragraphSpacing"),
        wrapStyle = WrapStyle.valueOf(engine.block.getEnum(designBlock, "${namespace}wrapStyle")),
        fontFamilyWeight = currentFont?.weight,
        availableWeights = typeface?.fonts?.sortedBy { it.weight.value + if (it.style == FontStyle.ITALIC) 1000 else 0 }?.map {
            FontData(
                typeface = typeface,
                uri = it.uri,
                weight = androidx.compose.ui.text.font
                    .FontWeight(it.weight.value),
                style = it.style,
                subFamily = it.subFamily,
            )
        } ?: emptyList(),
        fontFamilyStyle = currentFont?.style,
        subFamily = currentFont?.subFamily ?: "",
        isSubFamilyMixed = typeface != null && currentFont == null,
        isCaption = engine.block.isCaption(designBlock),
        isInTextChain = engine.block.isInTextChain(designBlock),
        hasNextTextBlock = engine.block.hasNextTextBlock(designBlock),
    ).withHyphenation(designBlock, engine).withAuthoredBaselines(pathLayout == TextPathLayout.Artwork)
}

// Captions have no hyphenation, automatic font size or writing mode properties, so their state keeps the defaults.
private fun FormatUiState.withHyphenation(
    designBlock: DesignBlock,
    engine: Engine,
): FormatUiState {
    if (isCaption) return this
    val isOn = engine.block.getEnum(designBlock, "text/hyphens") == "Auto"
    return copy(
        isHyphenationOn = isOn,
        languageTag = engine.block.getString(designBlock, "text/languageTag"),
        hyphenationLanguages = engine.editor.getHyphenationLanguages(),
        isAutomaticFontSizeEnabled = engine.block.getBoolean(designBlock, "text/automaticFontSizeEnabled"),
        writingMode = WritingMode.valueOf(engine.block.getEnum(designBlock, "text/writingMode")),
    )
}
