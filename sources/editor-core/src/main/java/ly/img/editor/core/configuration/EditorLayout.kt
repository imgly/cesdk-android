package ly.img.editor.core.configuration

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import ly.img.editor.core.EditorContext

/**
 * How the editor arranges the canvas and the editing controls. Set it via [EditorConfigurationBuilder.layout].
 * New values can be added in a minor release, so compare a value with `==`, or give a `when` over this type an `else` branch.
 */
enum class EditorLayout {
    /**
     * The canvas fills the editor, and the bottom panel and the dock sit at the bottom. This is the default.
     */
    STACKED,

    /**
     * The canvas fills the leading half of the editor. The bottom panel and the dock form a column on the trailing half,
     * and the inspector bar replaces the dock in that column while a block is selected. Sheets open in the column.
     * The navigation bar stays on top, across the full width. In a right-to-left layout the column is on the left.
     *
     * This layout applies on an editor that has a visible bottom panel, such as the video editor, is at least 600 dp
     * wide and is at least three quarters as wide as it is tall. So a phone in landscape, an open foldable and a tablet
     * in landscape show this layout. Otherwise the editor shows [STACKED]: a phone in portrait, a folded foldable in
     * portrait and a tablet narrower than 4:3 in portrait do. An editor without a visible bottom panel, such as the
     * design or the photo editor, keeps its layout. The size is the editor's own size, not the screen's, so a
     * multi-window or split-screen editor uses its window. The editor checks the size whenever it changes, such as on
     * a fold, a rotation or a multi-window resize.
     *
     * A minor release can refine where this layout applies, so read [ly.img.editor.core.state.EditorState.layout] for
     * the layout that the editor shows.
     */
    SIDE_BY_SIDE,
}

@Composable
internal fun EditorContext.isSideBySideAsState(): State<Boolean> = remember(this) {
    state.map { it.layout == EditorLayout.SIDE_BY_SIDE }.distinctUntilChanged()
}.collectAsState(initial = state.value.layout == EditorLayout.SIDE_BY_SIDE)
