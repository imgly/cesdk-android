package ly.img.editor.base.ui.handler

import android.net.Uri
import ly.img.editor.base.dock.options.format.SizeModeUi
import ly.img.editor.base.dock.options.format.TextOverflowUi
import ly.img.editor.base.dock.options.format.VerticalAlignment
import ly.img.editor.base.dock.options.format.WrapStyle
import ly.img.editor.base.dock.options.format.WritingMode
import ly.img.editor.base.dock.options.textonpath.TextOnPathUiState
import ly.img.editor.base.engine.changesAny
import ly.img.editor.base.engine.editedTextBlocks
import ly.img.editor.base.engine.hasNextTextBlock
import ly.img.editor.base.engine.isCaption
import ly.img.editor.base.engine.isInTextChain
import ly.img.editor.base.engine.setTextLineHeightAtCursor
import ly.img.editor.base.engine.textCursorParagraphIndices
import ly.img.editor.base.engine.textFontSize
import ly.img.editor.base.engine.textProperty
import ly.img.editor.base.engine.textStyleTarget
import ly.img.editor.base.engine.toEngineColor
import ly.img.editor.base.ui.BlockEvent.OnBoldToggle
import ly.img.editor.base.ui.BlockEvent.OnChangeAutomaticFontSize
import ly.img.editor.base.ui.BlockEvent.OnChangeFont
import ly.img.editor.base.ui.BlockEvent.OnChangeFontSize
import ly.img.editor.base.ui.BlockEvent.OnChangeHorizontalAlignment
import ly.img.editor.base.ui.BlockEvent.OnChangeHorizontalScale
import ly.img.editor.base.ui.BlockEvent.OnChangeHyphenation
import ly.img.editor.base.ui.BlockEvent.OnChangeLanguageTag
import ly.img.editor.base.ui.BlockEvent.OnChangeLetterCasing
import ly.img.editor.base.ui.BlockEvent.OnChangeLetterSpacing
import ly.img.editor.base.ui.BlockEvent.OnChangeLineHeight
import ly.img.editor.base.ui.BlockEvent.OnChangeListStyle
import ly.img.editor.base.ui.BlockEvent.OnChangeParagraphSpacing
import ly.img.editor.base.ui.BlockEvent.OnChangeScriptStyle
import ly.img.editor.base.ui.BlockEvent.OnChangeSizeMode
import ly.img.editor.base.ui.BlockEvent.OnChangeTextHighlightColor
import ly.img.editor.base.ui.BlockEvent.OnChangeTextHighlightEnabled
import ly.img.editor.base.ui.BlockEvent.OnChangeTextOnPathFlipped
import ly.img.editor.base.ui.BlockEvent.OnChangeTextOnPathOffset
import ly.img.editor.base.ui.BlockEvent.OnChangeTextOverflow
import ly.img.editor.base.ui.BlockEvent.OnChangeTypeface
import ly.img.editor.base.ui.BlockEvent.OnChangeVerticalAlignment
import ly.img.editor.base.ui.BlockEvent.OnChangeWrapStyle
import ly.img.editor.base.ui.BlockEvent.OnChangeWritingMode
import ly.img.editor.base.ui.BlockEvent.OnInsertSoftHyphen
import ly.img.editor.base.ui.BlockEvent.OnItalicToggle
import ly.img.editor.base.ui.BlockEvent.OnSelectTextOnPath
import ly.img.editor.base.ui.BlockEvent.OnStrikethroughToggle
import ly.img.editor.base.ui.BlockEvent.OnUnderlineToggle
import ly.img.editor.core.ui.EventsHandler
import ly.img.editor.core.ui.inject
import ly.img.editor.core.ui.register
import ly.img.engine.DesignBlock
import ly.img.engine.Engine
import ly.img.engine.HorizontalAlignment
import ly.img.engine.ListStyle
import ly.img.engine.SizeMode
import ly.img.engine.Typeface
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Register all events related to text block.
 * @param engine Lambda returning the engine instance
 * @param block Lambda returning the block instance
 */
@Suppress("NAME_SHADOWING")
fun EventsHandler.textBlockEvents(
    engine: () -> Engine,
    block: () -> DesignBlock,
) {
    // Inject the dependencies
    val engine by inject(engine)
    val block by inject(block)

    fun onChangeFont(
        fontUri: Uri,
        typeface: Typeface,
    ) {
        engine.block.setFont(
            blocks = engine.editedTextBlocks(block),
            fontFileUri = fontUri,
            typeface = typeface,
        )
        engine.editor.addUndoStep()
    }

    fun onChangeTypeface(typeface: Typeface) {
        engine.block.setTypeface(
            blocks = engine.editedTextBlocks(block),
            typeface = typeface,
        )
        engine.editor.addUndoStep()
    }

    fun onBoldToggle() {
        engine.block.toggleBoldFont(blocks = engine.editedTextBlocks(block))
        engine.editor.addUndoStep()
    }

    fun onItalicToggle() {
        engine.block.toggleItalicFont(blocks = engine.editedTextBlocks(block))
        engine.editor.addUndoStep()
    }

    fun onUnderlineToggle() {
        engine.block.toggleTextDecorationUnderline(blocks = engine.editedTextBlocks(block))
        engine.editor.addUndoStep()
    }

    fun onStrikethroughToggle() {
        engine.block.toggleTextDecorationStrikethrough(blocks = engine.editedTextBlocks(block))
        engine.editor.addUndoStep()
    }

    register<OnBoldToggle> {
        onBoldToggle()
    }

    register<OnItalicToggle> {
        onItalicToggle()
    }

    register<OnUnderlineToggle> {
        onUnderlineToggle()
    }

    register<OnStrikethroughToggle> {
        onStrikethroughToggle()
    }

    register<OnChangeTextHighlightColor> {
        val (target, range) = engine.block.textStyleTarget(block)
        engine.block.setTextBackgroundColor(target, it.color.toEngineColor(), range.first, range.last)
    }

    register<OnChangeTextHighlightEnabled> {
        val (target, range) = engine.block.textStyleTarget(block)
        engine.block.setTextBackgroundColorEnabled(target, it.enabled, range.first, range.last)
    }

    register<OnInsertSoftHyphen> {
        // The cursor range is null outside text edit mode. It and `replaceText` both count UTF-16 units.
        val cursor = engine.block.getTextCursorRange() ?: return@register
        engine.block.replaceText(block, SOFT_HYPHEN, cursor.first, cursor.last)
        val afterHyphen = cursor.first + 1
        engine.block.setTextCursorRange(afterHyphen..afterHyphen)
        engine.editor.addUndoStep()
    }

    register<OnChangeFont> {
        onChangeFont(it.fontUri, it.typeface)
    }

    // A size picked while Auto is on turns Auto off first, so the frame height grows to the text again.
    register<OnChangeFontSize> {
        val blocks = engine.editedTextBlocks(block)
        // Several blocks show no Auto switch, so the size goes to every block as is.
        if (blocks.size > 1) {
            engine.block.setTextFontSize(blocks, it.fontSize)
            return@register
        }
        // Captions have no automatic font size property.
        if (!engine.block.isCaption(block) && engine.block.getBoolean(block, AUTOMATIC_FONT_SIZE_ENABLED)) {
            engine.block.setHeightMode(block, SizeMode.AUTO)
            engine.block.setBoolean(block, AUTOMATIC_FONT_SIZE_ENABLED, false)
        }
        engine.block.setTextFontSize(block, it.fontSize)
    }

    // On fixes the frame at its current size, so the fitted size shows. The range matches the web editor.
    // The engine refuses On for a frame of a text chain, so check it before the frame changes.
    register<OnChangeAutomaticFontSize> {
        if (engine.block.getBoolean(block, AUTOMATIC_FONT_SIZE_ENABLED) == it.enabled) return@register
        if (it.enabled && engine.block.isInTextChain(block)) return@register
        if (it.enabled) {
            val fontSize = engine.block.textFontSize(block)
            engine.block.setWidth(block, engine.block.getFrameWidth(block))
            engine.block.setHeight(block, engine.block.getFrameHeight(block))
            engine.block.setWidthMode(block, SizeMode.ABSOLUTE)
            engine.block.setHeightMode(block, SizeMode.ABSOLUTE)
            engine.block.setBoolean(block, AUTOMATIC_FONT_SIZE_ENABLED, true)
            engine.block.setFloat(block, "text/minAutomaticFontSize", (fontSize * 0.5f).roundToInt().toFloat())
            engine.block.setFloat(block, "text/maxAutomaticFontSize", fontSize)
        } else {
            engine.block.setHeightMode(block, SizeMode.AUTO)
            engine.block.setBoolean(block, AUTOMATIC_FONT_SIZE_ENABLED, false)
        }
        engine.editor.addUndoStep()
    }

    register<OnChangeTypeface> {
        onChangeTypeface(it.typeface)
    }

    register<OnChangeHorizontalAlignment> {
        val blocks = engine.editedTextBlocks(block)
        if (blocks.size > 1) {
            val current = blocks.map { designBlock -> engine.block.getEnum(designBlock, "text/horizontalAlignment") }
            if (changesAny(current, it.alignment.name)) {
                engine.block.setTextHorizontalAlignment(blocks, it.alignment)
                engine.editor.addUndoStep()
            }
            return@register
        }
        val property = engine.block.textProperty(block, "horizontalAlignment")
        if (HorizontalAlignment.valueOf(engine.block.getEnum(block, property)) != it.alignment) {
            engine.block.setEnum(block, property, it.alignment.name)
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeVerticalAlignment> {
        val property = engine.block.textProperty(block, "verticalAlignment")
        if (VerticalAlignment.valueOf(engine.block.getEnum(block, property)) != it.alignment) {
            engine.block.setEnum(block, property, it.alignment.name)
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeWritingMode> {
        if (it.writingMode != WritingMode.Horizontal && engine.block.isInTextChain(block)) return@register
        if (WritingMode.valueOf(engine.block.getEnum(block, "text/writingMode")) != it.writingMode) {
            engine.block.setEnum(block, "text/writingMode", it.writingMode.name)
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeWrapStyle> {
        val property = engine.block.textProperty(block, "wrapStyle")
        if (WrapStyle.valueOf(engine.block.getEnum(block, property)) != it.wrapStyle) {
            engine.block.setEnum(block, property, it.wrapStyle.name)
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeLetterSpacing> {
        engine.block.setFloat(block, engine.block.textProperty(block, "letterSpacing"), it.spacing)
    }

    register<OnChangeHorizontalScale> {
        val (target, range) = engine.block.textStyleTarget(block)
        engine.block.setTextHorizontalScale(target, it.scale, range.first, range.last)
    }

    register<OnChangeParagraphSpacing> {
        engine.block.setFloat(block, engine.block.textProperty(block, "paragraphSpacing"), it.spacing)
    }

    register<OnChangeLineHeight> {
        engine.block.setTextLineHeightAtCursor(block, it.height)
    }

    register<OnChangeSizeMode> {
        val changedSizeMode = it.sizeMode

        val (newHeightMode, newWidthMode) = when (changedSizeMode) {
            SizeModeUi.ABSOLUTE ->
                Pair(SizeMode.ABSOLUTE, SizeMode.ABSOLUTE)
            SizeModeUi.AUTO_HEIGHT ->
                Pair(SizeMode.AUTO, SizeMode.ABSOLUTE)
            SizeModeUi.AUTO_SIZE ->
                Pair(SizeMode.AUTO, SizeMode.AUTO)
            SizeModeUi.UNKNOWN -> throw IllegalStateException("Unknown size mode")
        }
        // The engine refuses Auto height while the text continues in a next frame, so check it before the width changes.
        if (newHeightMode == SizeMode.AUTO && engine.block.hasNextTextBlock(block)) return@register

        if (
            newWidthMode != engine.block.getWidthMode(block) ||
            newHeightMode != engine.block.getHeightMode(block)
        ) {
            if (newWidthMode == SizeMode.ABSOLUTE) {
                engine.block.setWidth(block, engine.block.getFrameWidth(block))
            }
            if (newHeightMode == SizeMode.ABSOLUTE) {
                engine.block.setHeight(block, engine.block.getFrameHeight(block))
            }

            engine.block.setHeightMode(block, newHeightMode)
            engine.block.setWidthMode(block, newWidthMode)
            // The engine fits the font size only in a fixed frame, so a frame that grows with its text ends Auto.
            if (newHeightMode == SizeMode.AUTO) {
                engine.block.setBoolean(block, AUTOMATIC_FONT_SIZE_ENABLED, false)
            }
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeTextOverflow> {
        if (it.overflow == TextOverflowUi.SHOW && engine.block.hasNextTextBlock(block)) return@register
        engine.block.setBoolean(
            block,
            engine.block.textProperty(block, "clipLinesOutsideOfFrame"),
            it.overflow != TextOverflowUi.SHOW,
        )
        engine.block.setBoolean(
            block,
            engine.block.textProperty(block, "ellipsizeOverflow"),
            it.overflow == TextOverflowUi.ELLIPSIS,
        )
        engine.editor.addUndoStep()
    }

    // Off writes Manual, not None, so soft hyphens in the text still break.
    register<OnChangeHyphenation> {
        val hyphens = if (it.enabled) "Auto" else "Manual"
        if (engine.block.getEnum(block, "text/hyphens") == hyphens) return@register
        engine.block.setEnum(block, "text/hyphens", hyphens)
        if (it.enabled && engine.block.getString(block, "text/languageTag").isEmpty()) {
            val languageTag = defaultHyphenationLanguage(engine.editor.getHyphenationLanguages(), Locale.getDefault())
            engine.block.setString(block, "text/languageTag", languageTag)
        }
        engine.editor.addUndoStep()
    }

    register<OnChangeLanguageTag> {
        if (engine.block.getString(block, "text/languageTag") != it.languageTag) {
            engine.block.setString(block, "text/languageTag", it.languageTag)
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeLetterCasing> {
        val casing = it.casing
        val (target, range) = engine.block.textStyleTarget(block)
        val cases = engine.block.getTextCases(target, range.first, range.last)
        if (cases.any { case -> case != casing }) {
            engine.block.setTextCase(target, casing, range.first, range.last)
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeScriptStyle> {
        val scriptStyle = it.scriptStyle
        val (target, range) = engine.block.textStyleTarget(block)
        val styles = engine.block.getTextScriptStyles(target, range.first, range.last)
        if (styles.any { style -> style != scriptStyle }) {
            engine.block.setTextScriptStyle(target, scriptStyle, range.first, range.last)
            engine.editor.addUndoStep()
        }
    }

    register<OnSelectTextOnPath> {
        if (engine.block.isInTextChain(block)) return@register
        val asset = it.asset
        if (asset == null) {
            engine.block.setTextOnPath(block, svgPath = null)
        } else {
            // The engine writes the preset text only when the preset makes a new block.
            // This block already exists, so the engine keeps its text.
            engine.asset.applyAssetSourceAsset(
                sourceId = TextOnPathUiState.SOURCE_ID,
                asset = asset,
                block = block,
            )
            // `setTextOnPath` (inside `applyAssetSourceAsset`) clears the external-ref hint; re-stamp it for the picker.
            engine.block.setString(block, "text/pathExternalRef", "${TextOnPathUiState.SOURCE_ID}|${asset.id}")
        }
        engine.editor.addUndoStep()
    }

    register<OnChangeTextOnPathFlipped> {
        if (engine.block.getTextOnPathFlipped(block) != it.flipped) {
            engine.block.setTextOnPathFlipped(block, flipped = it.flipped)
            engine.editor.addUndoStep()
        }
    }

    register<OnChangeTextOnPathOffset> {
        engine.block.setTextOnPathOffset(block, offset = it.offset)
    }

    register<OnChangeListStyle> {
        val paragraphIndices = engine.block.textCursorParagraphIndices(block)
        val currentStyle = runCatching {
            engine.block.getTextListStyle(block, paragraphIndices?.firstOrNull() ?: 0)
        }.getOrDefault(ListStyle.NONE)
        val newStyle = if (currentStyle == it.listStyle) ListStyle.NONE else it.listStyle
        if (paragraphIndices != null) {
            paragraphIndices.forEach { index ->
                engine.block.setTextListStyle(block, newStyle, paragraphIndex = index)
            }
        } else {
            engine.block.setTextListStyle(block, newStyle, paragraphIndex = -1)
        }
        engine.editor.addUndoStep()
    }
}

/**
 * The tag that turning hyphenation on writes into an empty `text/languageTag`: the [locale] when [languages] has it,
 * else its primary language, else "en-US". Engine tags are lower case, so the match ignores case.
 */
internal fun defaultHyphenationLanguage(
    languages: List<String>,
    locale: Locale,
): String {
    fun find(tag: String) = languages.firstOrNull { it.equals(tag, ignoreCase = true) }
    return find(locale.toLanguageTag()) ?: find(locale.language) ?: "en-US"
}

private const val SOFT_HYPHEN = "\u00AD"
private const val AUTOMATIC_FONT_SIZE_ENABLED = "text/automaticFontSizeEnabled"
