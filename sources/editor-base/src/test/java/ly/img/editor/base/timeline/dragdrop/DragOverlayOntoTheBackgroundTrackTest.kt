package ly.img.editor.base.timeline.dragdrop

import ly.img.editor.base.timeline.clip.ClipType
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * An overlay clip on a track of two clips is dragged onto the background row, from 300 px to 360 px, which holds two
 * 5 s clips. The drop resolves to the background track, and the clip lands in the background order at the pointer,
 * packed after the clips before it.
 */
class DragOverlayOntoTheBackgroundTrackTest {
    // @requirement(multiple-tracks/background-track/drag-overlay-to-background)
    @Test
    fun aVideoDroppedOnTheBackgroundRowLandsOnTheBackgroundTrack() = assertDrop(ClipType.Video)

    // @requirement(multiple-tracks/background-track/drag-overlay-to-background)
    @Test
    fun anImageDroppedOnTheBackgroundRowLandsOnTheBackgroundTrack() = assertDrop(ClipType.Image)

    private fun assertDrop(type: ClipType) {
        val dragged = clip(id = DRAGGED, start = 1.0, duration = 3.0, type = type)
        val overlay = foregroundTrack(10, dragged, clip(id = 3, start = 6.0, type = type))
        val background = backgroundTrack(
            clip(id = A, start = 0.0, type = ClipType.Image, inBackground = true),
            clip(id = B, start = 5.0, type = ClipType.Image, inBackground = true),
        )

        val zone = resolveDropZone(
            pointerY = 330f,
            sourceTrackId = overlay.id,
            draggedClipType = type,
            backgroundTrack = background,
            backgroundFrame = BACKGROUND_FRAME,
            captionFrame = null,
            sortedCandidates = listOf(candidate(overlay, tracksIndex = 0, top = 200f, bottom = 240f)),
        )
        assertEquals("The drop zone", DropZone.ExistingTrack(background), zone)

        val (slot, shifted) = dropInto(background, dragged, desiredStart = 6.0, pointerTime = 7.0, fromBackground = false)
        assertEquals("The background slot", 1, slot!!.insertIndex)
        assertEquals("The start of the dropped clip", 5.seconds, slot.dropStart)
        assertEquals("The background clips after the drop", mapOf(B to 8.seconds), shifted)
    }

    private companion object {
        const val A = 1
        const val B = 2
        const val DRAGGED = 9
    }
}
