package ly.img.editor.base.timeline.dragdrop

import ly.img.editor.base.timeline.clip.ClipType
import ly.img.editor.base.timeline.track.Track
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * The only overlay clip of the timeline, on a row from 100 px to 140 px above the background track, is dragged above
 * its row or into the space between its row and the background track. Both drops resolve to its own track, so the
 * clip stays on its row.
 */
class LoneOverlayStaysOnItsTrackTest {
    // @requirement(multiple-tracks/moving-clips-between-tracks/single-overlay-stays-on-track)
    @Test
    fun aLoneVideoDraggedAboveItsRowStaysOnItsTrack() = assertStays(ClipType.Video, pointerY = 20f)

    // @requirement(multiple-tracks/moving-clips-between-tracks/single-overlay-stays-on-track)
    @Test
    fun aLoneVideoDraggedBelowItsRowStaysOnItsTrack() = assertStays(ClipType.Video, pointerY = 200f)

    // @requirement(multiple-tracks/moving-clips-between-tracks/single-overlay-stays-on-track)
    @Test
    fun aLoneTextDraggedAboveItsRowStaysOnItsTrack() = assertStays(ClipType.Text, pointerY = 20f)

    private fun assertStays(
        type: ClipType,
        pointerY: Float,
    ) {
        val track = foregroundTrack(10, clip(id = 1, start = 0.0, type = type))

        val zone = resolveDropZone(
            pointerY = pointerY,
            sourceTrackId = track.id,
            draggedClipType = type,
            backgroundTrack = Track.background(),
            backgroundFrame = BACKGROUND_FRAME,
            captionFrame = null,
            sortedCandidates = listOf(candidate(track, tracksIndex = 0, top = 100f, bottom = 140f)),
        )

        assertEquals("The drop zone", DropZone.ExistingTrack(track), zone)
    }
}
