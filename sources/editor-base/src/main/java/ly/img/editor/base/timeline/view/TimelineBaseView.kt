package ly.img.editor.base.timeline.view

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import kotlinx.coroutines.launch
import ly.img.editor.base.timeline.state.TimelineConfiguration
import ly.img.editor.base.timeline.state.TimelineState
import ly.img.editor.base.ui.BlockEvent
import ly.img.editor.base.ui.Event
import ly.img.editor.base.ui.isSideBySideAsState
import ly.img.editor.core.LocalEditorScope
import ly.img.editor.core.component.EditorComponent
import ly.img.editor.core.component.data.TimelineHeight
import ly.img.editor.core.ui.utils.detectZoomGestures
import ly.img.editor.core.ui.utils.toDp
import ly.img.editor.core.ui.utils.toPx

@Composable
internal fun TimelineBaseView(
    timelineState: TimelineState,
    onEvent: (Event) -> Unit,
    height: TimelineHeight,
    addAudioButton: EditorComponent<*>?,
    content: @Composable BoxWithConstraintsScope.(ScrollState) -> Unit,
) {
    val zoomState = timelineState.zoomState
    // Coerced, otherwise a negative track count subtracts from the height below.
    val visibleTracksCount = when (height) {
        is TimelineHeight.Dynamic ->
            timelineState.dataSource.tracks.size.toFloat().coerceAtMost(height.maximumTracks.toFloat())
        is TimelineHeight.Fixed -> height.tracks.toFloat()
    }.coerceAtLeast(0f)
    // Mirrors the condition under which TimelineContentView renders the button, so that a removed or
    // hidden "Add Audio" button does not leave an empty row at the bottom of the timeline.
    val hasAddAudioButton = addAudioButton?.visible == true
    val timelineViewHeight = with(TimelineConfiguration) {
        val backgroundTrackHeight = clipHeight + clipPadding * 2
        val addAudioButtonHeight = if (hasAddAudioButton) backgroundTrackHeight else 0.dp
        backgroundTrackDividerHeight + rulerHeight + backgroundTrackHeight + addAudioButtonHeight +
            visibleTracksCount * clipHeight + visibleTracksCount.toInt() * clipPadding
    }

    val editorContext = LocalEditorScope.current.run { editorContext }
    val isSideBySide by editorContext.isSideBySideAsState()

    val scrollState = rememberScrollState()
    val playerState = timelineState.playerState

    // A nested-scroll connection, not a snapshotFlow gated on `isScrollInProgress`: the flag clears in the same
    // snapshot as the last fling step, so that gate drops the step. Drag auto-scroll uses `scrollBy`, which
    // dispatches no nested scroll, so a clip drag needs no guard here.
    val onePxInDp = 1f.toDp()
    val seekOnUserScroll = remember(scrollState, timelineState, onePxInDp) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (consumed.x != 0f) {
                    val time = if (scrollState.value >= scrollState.maxValue) {
                        timelineState.totalDuration
                    } else {
                        zoomState.toSeconds(scrollState.value * onePxInDp).coerceAtMost(timelineState.totalDuration)
                    }
                    playerState.setPlaybackTime(time)
                }
                return Offset.Zero
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(top = TimelineConfiguration.clipPadding)
            // The side-by-side column gives the timeline all the height between the player bar and the dock.
            .then(if (isSideBySide) Modifier.fillMaxHeight() else Modifier.height(timelineViewHeight))
            // Publish the viewport's window space frame so drag auto-scroll can
            // compute pointer distance from the leading/trailing edges.
            .onGloballyPositioned { coordinates ->
                val rect = coordinates.boundsInWindow()
                if (timelineState.dragDrop.viewportFrame != rect) {
                    timelineState.dragDrop.viewportFrame = rect
                }
            }
            .pointerInput(Unit) {
                detectZoomGestures(
                    onZoom = { zoom ->
                        timelineState.setZoom(zoom)
                    },
                    onZoomEnd = {
                        timelineState.refreshZoomDependentThumbnails()
                    },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    onEvent(BlockEvent.OnDeselect)
                }
            }
            .nestedScroll(seekOnUserScroll),
    ) {
        val coroutineScope = rememberCoroutineScope()

        // Play/Pause playback on scroll end/start
        val isScrollInProgress = scrollState.isScrollInProgress
        var playerWasPlayingBeforeScrollStart by remember { mutableStateOf(false) }
        LaunchedEffect(isScrollInProgress) {
            if (isScrollInProgress) {
                playerWasPlayingBeforeScrollStart = playerState.isPlaying
                playerState.pause()
            } else {
                if (playerWasPlayingBeforeScrollStart && playerState.playheadPosition < timelineState.totalDuration) {
                    playerState.play()
                }
            }
        }

        // Set scroll position corresponding to playback time
        val oneDpInPx = 1.dp.toPx()
        LaunchedEffect(playerState.playheadPosition, zoomState.zoomLevel) {
            // If user is scrolling, no need to reset the scroll position
            if (isScrollInProgress) return@LaunchedEffect
            coroutineScope.launch {
                scrollState.scrollTo(
                    (zoomState.toDp(playerState.playheadPosition).value * oneDpInPx).toInt(),
                )
            }
        }

        content(scrollState)
    }
}
