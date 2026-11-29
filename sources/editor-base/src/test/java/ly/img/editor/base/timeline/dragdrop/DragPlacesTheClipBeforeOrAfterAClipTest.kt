package ly.img.editor.base.timeline.dragdrop

import ly.img.editor.base.timeline.clip.ClipType
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * A 3 s clip from another track is dragged onto a track of 5 s clips. The pointer's side of a clip's centre decides
 * whether the clip lands before or after it. Clips that touch the drop move right to make room, and a gap that does
 * not block the drop stays as it is, before the clip or after it.
 */
class DragPlacesTheClipBeforeOrAfterAClipTest {
    private val dragged = clip(id = DRAGGED, start = 20.0, duration = 3.0)

    // @requirement(multiple-tracks/multi-clip-tracks/place-before-after)
    @Test
    fun aDropBeforeTouchingClipsPlacesTheClipFirstAndPushesTheClipsRight() {
        val track = foregroundTrack(TRACK, clip(id = A, start = 0.0), clip(id = B, start = 5.0))

        val (slot, shifted) = dropInto(track, dragged, desiredStart = 0.0, pointerTime = 1.0)

        assertEquals("The slot", 0, slot!!.insertIndex)
        assertEquals("The start of the dropped clip", 0.seconds, slot.dropStart)
        assertEquals("The clips after the drop", mapOf(A to 3.seconds, B to 8.seconds), shifted)
    }

    // @requirement(multiple-tracks/multi-clip-tracks/place-before-after)
    @Test
    fun aDropAfterTheLastClipPlacesTheClipAfterItAndMovesNothing() {
        val track = foregroundTrack(TRACK, clip(id = A, start = 0.0), clip(id = B, start = 5.0))

        val (slot, shifted) = dropInto(track, dragged, desiredStart = 12.0, pointerTime = 13.0)

        assertEquals("The slot", 2, slot!!.insertIndex)
        assertEquals("The start of the dropped clip", 12.seconds, slot.dropStart)
        assertEquals("Clips that moved", emptyMap<Int, Any>(), shifted)
    }

    // @requirement(multiple-tracks/multi-clip-tracks/place-before-after)
    @Test
    fun aDropBeforeAClipWithRoomInFrontOfItKeepsTheGapToThatClip() {
        val track = foregroundTrack(TRACK, clip(id = A, start = 10.0))

        val (slot, shifted) = dropInto(track, dragged, desiredStart = 2.0, pointerTime = 3.0)

        assertEquals("The slot", 0, slot!!.insertIndex)
        assertEquals("The start of the dropped clip", 2.seconds, slot.dropStart)
        assertEquals("Clips that moved", emptyMap<Int, Any>(), shifted)
    }

    // @requirement(multiple-tracks/multi-clip-tracks/place-before-after)
    @Test
    fun aDropAfterAClipWithRoomInFrontOfItKeepsTheGapBeforeThatClip() {
        val track = foregroundTrack(TRACK, clip(id = A, start = 10.0))

        val (slot, shifted) = dropInto(track, dragged, desiredStart = 20.0, pointerTime = 21.0)

        assertEquals("The slot", 1, slot!!.insertIndex)
        assertEquals("The start of the dropped clip", 20.seconds, slot.dropStart)
        assertEquals("Clips that moved", emptyMap<Int, Any>(), shifted)
    }

    // @requirement(multiple-tracks/multi-clip-tracks/pointer-picks-the-slot)
    @Test
    fun thePointerOverTheFirstHalfOfTheFirstClipPlacesAClipOfAnyLengthBeforeIt() {
        for (length in DRAGGED_LENGTHS) {
            val track = foregroundTrack(TRACK, clip(id = A, start = 0.0), clip(id = B, start = 5.0))

            val (slot, _) = dropInto(track, clip(id = DRAGGED, start = 20.0, duration = length), desiredStart = 1.0, pointerTime = 2.0)

            assertEquals("The slot of a $length s clip", 0, slot!!.insertIndex)
        }
    }

    // @requirement(multiple-tracks/multi-clip-tracks/pointer-picks-the-slot)
    @Test
    fun thePointerOverTheSecondHalfOfTheFirstClipPlacesAClipOfAnyLengthAfterIt() {
        for (length in DRAGGED_LENGTHS) {
            val track = foregroundTrack(TRACK, clip(id = A, start = 0.0), clip(id = B, start = 5.0))

            val (slot, _) = dropInto(track, clip(id = DRAGGED, start = 20.0, duration = length), desiredStart = 2.0, pointerTime = 3.0)

            assertEquals("The slot of a $length s clip", 1, slot!!.insertIndex)
        }
    }

    // @requirement(multiple-tracks/multi-clip-tracks/pointer-picks-the-slot)
    @Test
    fun onAnAudioTrackThePointerPicksTheSideOfTheClipItIsOver() {
        for (length in DRAGGED_LENGTHS) {
            val audio = { id: Int, start: Double -> clip(id = id, start = start, type = ClipType.Audio) }
            val dragged = clip(id = DRAGGED, start = 20.0, duration = length, type = ClipType.Audio)

            val (before, _) = dropInto(foregroundTrack(TRACK, audio(A, 0.0), audio(B, 5.0)), dragged, desiredStart = 6.0, pointerTime = 7.0)
            val (after, _) = dropInto(foregroundTrack(TRACK, audio(A, 0.0), audio(B, 5.0)), dragged, desiredStart = 7.0, pointerTime = 8.0)

            assertEquals("The slot of a $length s clip over the first half of the second clip", 1, before!!.insertIndex)
            assertEquals("The slot of a $length s clip over the second half of the second clip", 2, after!!.insertIndex)
        }
    }

    private companion object {
        const val TRACK = 100
        const val A = 1
        const val B = 2
        const val DRAGGED = 9

        /** A dragged clip shorter than half a 5 s clip, and one longer than the whole track. */
        val DRAGGED_LENGTHS = listOf(1.0, 20.0)
    }
}
