package ly.img.editor.base.timeline.dragdrop

import ly.img.editor.base.timeline.clip.ClipType
import ly.img.editor.base.timeline.track.Track
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * A clip on a track of two clips is dragged down onto the row of another track of its kind, or onto the row of a track
 * of the other kind between them. The rows are 40 px high with 10 px between them, and the background track is below
 * them. Only the tracks of the dragged clip's kind are drop candidates, so the row of the other kind is a gap where a
 * new track goes.
 */
class DragMovesTheClipToAnotherTrackOfItsKindTest {
    // @requirement(multiple-tracks/moving-clips-between-tracks/drag-between-tracks)
    @Test
    fun anOverlayDroppedOnTheRowOfAnotherOverlayTrackLandsOnThatTrack() = assertDropOnTheSecondTrack(ClipType.Video)

    // @requirement(multiple-tracks/moving-clips-between-tracks/drag-between-tracks)
    @Test
    fun anAudioClipDroppedOnTheRowOfAnotherAudioTrackLandsOnThatTrack() = assertDropOnTheSecondTrack(ClipType.Audio)

    private fun assertDropOnTheSecondTrack(type: ClipType) {
        val dragged = clip(id = 1, start = 0.0, type = type)
        val source = foregroundTrack(10, dragged, clip(id = 2, start = 5.0, type = type))
        val target = foregroundTrack(20, clip(id = 3, start = 0.0, type = type))
        val other = foregroundTrack(30, clip(id = 4, start = 0.0, type = if (type == ClipType.Audio) ClipType.Video else ClipType.Audio))
        val rows = listOf(source, other, target)

        fun dropAt(pointerY: Float) = resolveDropZone(
            pointerY = pointerY,
            sourceTrackId = source.id,
            draggedClipType = type,
            backgroundTrack = Track.background(),
            backgroundFrame = BACKGROUND_FRAME,
            captionFrame = null,
            sortedCandidates = candidatesFor(rows, dragged),
        )

        assertEquals("The drop zone", DropZone.ExistingTrack(target), dropAt(pointerY = 120f))
        assertEquals("The drop zone on the row of the other kind", DropZone.NewTrack(insertAt = 1), dropAt(pointerY = 70f))
    }
}
