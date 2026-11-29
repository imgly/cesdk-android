package ly.img.editor.base.timeline.dragdrop

import ly.img.editor.base.timeline.clip.ClipType
import ly.img.editor.base.timeline.track.Track
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * A clip of the background row, from 300 px to 360 px, is dragged up onto the row of an overlay track, from 200 px to
 * 240 px, or into the space above that row. The drop resolves to that overlay track or to a new overlay track, never to
 * the background track.
 */
class DragBackgroundClipOntoAnOverlayTrackTest {
    // @requirement(multiple-tracks/background-track/drag-background-to-overlay)
    @Test
    fun aBackgroundClipDroppedOnAnOverlayRowLandsOnThatOverlayTrack() {
        val (overlay, zone) = drag(pointerY = 220f)

        assertEquals("The drop zone", DropZone.ExistingTrack(overlay), zone)
    }

    // @requirement(multiple-tracks/background-track/drag-background-to-overlay)
    @Test
    fun aBackgroundClipDroppedAboveTheOverlayRowsLandsOnANewOverlayTrack() {
        val (_, zone) = drag(pointerY = 150f)

        assertEquals("The drop zone", DropZone.NewTrack(insertAt = 0), zone)
    }

    // @requirement(multiple-tracks/background-track/drag-background-to-overlay)
    @Test
    fun aBackgroundClipDroppedAboveAnEmptyOverlayAreaLandsOnANewOverlayTrack() {
        val zone = resolveDropZone(
            pointerY = 150f,
            sourceTrackId = Track.background().id,
            draggedClipType = ClipType.Video,
            backgroundTrack = background(),
            backgroundFrame = BACKGROUND_FRAME,
            captionFrame = null,
            sortedCandidates = emptyList(),
        )

        assertEquals("The drop zone", DropZone.NewTrack(insertAt = 0), zone)
    }

    private fun drag(pointerY: Float): Pair<Track, DropZone?> {
        val overlay = foregroundTrack(10, clip(id = 3, start = 0.0), clip(id = 4, start = 5.0))
        return overlay to resolveDropZone(
            pointerY = pointerY,
            sourceTrackId = Track.background().id,
            draggedClipType = ClipType.Video,
            backgroundTrack = background(),
            backgroundFrame = BACKGROUND_FRAME,
            captionFrame = null,
            sortedCandidates = listOf(candidate(overlay, tracksIndex = 0, top = 200f, bottom = 240f)),
        )
    }

    private fun background() = backgroundTrack(
        clip(id = 1, start = 0.0, inBackground = true),
        clip(id = 2, start = 5.0, inBackground = true),
    )
}
