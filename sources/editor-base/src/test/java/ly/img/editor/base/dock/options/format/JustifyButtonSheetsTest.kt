package ly.img.editor.base.dock.options.format

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.img.editor.base.dock.options.textonpath.TextOnPathAdjustments
import ly.img.editor.base.dock.options.textonpath.TextOnPathUiState
import ly.img.editor.base.ui.BlockEvent
import ly.img.editor.core.library.LibraryCategory
import ly.img.engine.FontStyle
import ly.img.engine.FontUnit
import ly.img.engine.FontWeight
import ly.img.engine.HorizontalAlignment
import ly.img.engine.ListStyle
import ly.img.engine.ScriptStyle
import ly.img.engine.TextCase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A path holds one line, so the sheets keep Justify visible but disabled on text on a path. */
@RunWith(AndroidJUnit4::class)
class JustifyButtonSheetsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun formatSheetEnablesJustifyOnPlainText() {
        compose.setContent { FormatOptionsSheet(uiState = formatUiState(isTextOnPath = false), onEvent = {}) }

        compose.onNodeWithContentDescription(JUSTIFY).assertIsEnabled()
    }

    // @requirement(text-justification/editor-controls/applies-justify)
    @Test
    fun formatSheetSendsJustifyOnTap() {
        val events = mutableListOf<Any>()
        compose.setContent { FormatOptionsSheet(uiState = formatUiState(isTextOnPath = false), onEvent = { events += it }) }

        compose.onNodeWithContentDescription(JUSTIFY).performClick()

        assertEquals(listOf(BlockEvent.OnChangeHorizontalAlignment(HorizontalAlignment.Justify)), events)
    }

    // @requirement(text-justification/editor-controls/not-offered-on-path)
    @Test
    fun formatSheetDisablesJustifyOnTextOnAPath() {
        compose.setContent { FormatOptionsSheet(uiState = formatUiState(isTextOnPath = true), onEvent = {}) }

        compose.onNodeWithContentDescription(JUSTIFY).assertIsNotEnabled()
        compose.onNodeWithContentDescription(LEFT).assertIsEnabled()
    }

    // @requirement(text-justification/editor-controls/not-offered-on-path)
    @Test
    fun textOnPathSheetDisablesJustify() {
        compose.setContent { TextOnPathAdjustments(uiState = textOnPathUiState(), onEvent = {}) }

        compose.onNodeWithContentDescription(JUSTIFY).assertIsNotEnabled()
        compose.onNodeWithContentDescription(LEFT).assertIsEnabled()
    }

    private fun textOnPathUiState() = TextOnPathUiState(
        curves = emptyList(),
        hasPath = true,
        horizontalAlignment = HorizontalAlignment.Left,
        effectiveHorizontalAlignment = HorizontalAlignment.Left,
        verticalAlignment = VerticalAlignment.Top,
        isFlipped = false,
        offset = 0f,
    )

    private fun formatUiState(isTextOnPath: Boolean) = FormatUiState(
        libraryCategory = LibraryCategory.Text,
        fontFamily = "Roboto",
        fontFamilyWeight = FontWeight.NORMAL,
        fontFamilyStyle = FontStyle.NORMAL,
        canToggleBold = true,
        canToggleItalic = true,
        isBold = false,
        isItalic = false,
        isUnderline = false,
        isStrikethrough = false,
        casing = TextCase.NORMAL,
        listStyle = ListStyle.NONE,
        scriptStyle = ScriptStyle.NORMAL,
        horizontalAlignment = HorizontalAlignment.Left,
        effectiveHorizontalAlignment = HorizontalAlignment.Left,
        verticalAlignment = VerticalAlignment.Top,
        fontSize = 16f,
        fontSizeUnit = FontUnit.POINT,
        letterSpacing = 0f,
        paragraphSpacing = 0f,
        lineHeight = 1f,
        overflow = TextOverflowUi.SHOW,
        hasOverflowOption = false,
        isTextOnPath = isTextOnPath,
        sizeMode = SizeModeUi.ABSOLUTE,
        isArrangeResizeAllowed = true,
        availableWeights = emptyList(),
        subFamily = "Regular",
        isSubFamilyMixed = false,
        isCaption = false,
        fontSizeRange = 6f..Float.POSITIVE_INFINITY,
        allowedTypefaces = emptyList(),
    )

    private companion object {
        const val JUSTIFY = "Justify Text"
        const val LEFT = "Align Text to the Left"
    }
}
