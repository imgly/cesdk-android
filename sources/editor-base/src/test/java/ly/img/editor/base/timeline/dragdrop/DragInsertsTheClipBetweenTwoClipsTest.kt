package ly.img.editor.base.timeline.dragdrop

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * A 3 s clip from another track is dragged between the first two 5 s clips of a track, with the pointer past the centre
 * of the first clip and before the centre of the second. The clips after the drop move right only when the gap is
 * shorter than the dropped clip.
 */
class DragInsertsTheClipBetweenTwoClipsTest {
    private val dragged = clip(id = DRAGGED, start = 30.0, duration = 3.0)

    // @requirement(multiple-tracks/multi-clip-tracks/insert-between-clips)
    @Test
    fun aDropBetweenTouchingClipsPushesTheLaterClipsRight() {
        val track = foregroundTrack(TRACK, clip(id = A, start = 0.0), clip(id = B, start = 5.0), clip(id = C, start = 10.0))

        val (slot, shifted) = dropInto(track, dragged, desiredStart = 5.0, pointerTime = 6.0)

        assertEquals("The slot", 1, slot!!.insertIndex)
        assertEquals("The start of the dropped clip", 5.seconds, slot.dropStart)
        assertEquals("The clips after the drop", mapOf(B to 8.seconds, C to 13.seconds), shifted)
    }

    // @requirement(multiple-tracks/multi-clip-tracks/insert-between-clips)
    @Test
    fun aDropIntoAGapLongEnoughForTheClipMovesNothing() {
        val track = foregroundTrack(TRACK, clip(id = A, start = 0.0), clip(id = B, start = 10.0))

        val (slot, shifted) = dropInto(track, dragged, desiredStart = 6.0, pointerTime = 6.5)

        assertEquals("The slot", 1, slot!!.insertIndex)
        assertEquals("The start of the dropped clip", 6.seconds, slot.dropStart)
        assertEquals("Clips that moved", emptyMap<Int, Any>(), shifted)
    }

    // @requirement(multiple-tracks/multi-clip-tracks/insert-between-clips)
    @Test
    fun aDropIntoAGapShorterThanTheClipPushesTheLaterClipsRight() {
        val track = foregroundTrack(TRACK, clip(id = A, start = 0.0), clip(id = B, start = 7.0), clip(id = C, start = 12.0))

        val (slot, shifted) = dropInto(track, dragged, desiredStart = 5.5, pointerTime = 6.0)

        assertEquals("The slot", 1, slot!!.insertIndex)
        assertEquals("The start of the dropped clip", 5.seconds, slot.dropStart)
        assertEquals("The clips after the drop", mapOf(B to 8.seconds, C to 13.seconds), shifted)
    }

    private companion object {
        const val TRACK = 100
        const val A = 1
        const val B = 2
        const val C = 3
        const val DRAGGED = 9
    }
}
