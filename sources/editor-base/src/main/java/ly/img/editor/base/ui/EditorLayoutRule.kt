package ly.img.editor.base.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import ly.img.editor.compose.bottomsheet.ModalBottomSheetDefaults
import ly.img.editor.core.EditorContext
import ly.img.editor.core.component.data.Height
import ly.img.editor.core.component.data.Size
import ly.img.editor.core.configuration.EditorLayout
import ly.img.editor.core.sheet.SheetStyle

// The Material medium window width class starts here, and Web uses the same breakpoint.
private val SIDE_BY_SIDE_MIN_WIDTH = 600.dp

// A 16:10 or 7:5 tablet in portrait is at most 0.714 as wide as tall, and an open foldable at least 0.78, so 0.75 separates
// them. A 4:3 tablet in portrait is 0.75 wide, so it is side by side: the editor reads no hinge, and no ratio separates it
// from a foldable.
private const val SIDE_BY_SIDE_MIN_WIDTH_TO_HEIGHT = 0.75F

// The library pads its content by the system bar under it, so the half detent loses that whole inset. 216 dp is the library's tallest first
// row whole: 8 dp top padding, a 64 dp header, a 48 dp section title and the 96 dp card of AssetLibraryUiConfig.contentRowHeight (open
// Pixel Fold emulator; font scale up to 2.0 and the audio and text list rows do not raise it).
private val SHORT_COLUMN_MIN_HALF_SHEET_HEIGHT = 216.dp

/**
 * Whether this layout shows the canvas and the editing controls side by side in an editor of [editor] size, by the
 * rule that [EditorLayout.SIDE_BY_SIDE] states. An editor that has not been measured yet has [Size.Zero], so it starts
 * stacked.
 */
internal fun EditorLayout.isSideBySide(
    editor: Size,
    hasBottomPanel: Boolean,
): Boolean = when (this) {
    EditorLayout.STACKED -> false
    EditorLayout.SIDE_BY_SIDE ->
        hasBottomPanel &&
            editor.width >= SIDE_BY_SIDE_MIN_WIDTH &&
            editor.width.value >= SIDE_BY_SIDE_MIN_WIDTH_TO_HEIGHT * editor.height.value
}

@Composable
internal fun EditorContext.isSideBySideAsState(): State<Boolean> = remember(this) {
    state.map { it.layout == EditorLayout.SIDE_BY_SIDE }.distinctUntilChanged()
}.collectAsState(initial = state.value.layout == EditorLayout.SIDE_BY_SIDE)

/**
 * The width of the side-by-side column in an editor of [editor] size. The editor has no androidx.window dependency, so it
 * knows no hinge position. Half lands on a vertical fold of a symmetric foldable, and the column crosses a horizontal fold.
 */
internal fun sideBySideColumnWidth(editor: Size): Dp = editor.width / 2

/**
 * Whether a side-by-side column is too short for a sheet at a partial height. [sheetAreaHeight] is the height that the
 * sheet moves in, below the navigation bar, and [bottomSystemInset] is the system bar under it.
 */
internal fun isShortSideBySideColumn(
    sheetAreaHeight: Dp,
    bottomSystemInset: Dp,
): Boolean = sheetAreaHeight * ModalBottomSheetDefaults.HalfExpandedFraction - bottomSystemInset < SHORT_COLUMN_MIN_HALF_SHEET_HEIGHT

/**
 * This style in a short side-by-side column: the sheet opens at the full column height, and a fractional maximum height
 * becomes the full column, so a sheet does not open cut off. A fixed maximum height stays.
 */
internal fun SheetStyle.inShortSideBySideColumn(): SheetStyle = copy(
    isHalfExpandingEnabled = false,
    maxHeight = if (maxHeight is Height.Fraction) Height.Fraction(1F) else maxHeight,
)
