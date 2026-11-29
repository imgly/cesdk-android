package ly.img.editor.base.timeline.dragdrop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * A 3 s clip is dragged left or right along its own track, alone on it or after a 5 s clip from 0 s, into empty space.
 * The drop starts the clip where it was released, and the drag is not the unmoved drop that the commit skips.
 */
class DragAlongTheTrackChangesTheStartTest {
    // @requirement(multiple-tracks/multi-clip-tracks/drag-changes-start-time)
    @Test
    fun aClipAloneOnItsTrackStartsLaterWhenDraggedRight() = assertDrop(alone = true, from = 3.0, to = 7.0)

    // @requirement(multiple-tracks/multi-clip-tracks/drag-changes-start-time)
    @Test
    fun aClipAloneOnItsTrackStartsEarlierWhenDraggedLeft() = assertDrop(alone = true, from = 3.0, to = 1.0)

    // @requirement(multiple-tracks/multi-clip-tracks/drag-changes-start-time)
    @Test
    fun aClipAfterAnotherClipStartsLaterWhenDraggedRightIntoEmptySpace() = assertDrop(alone = false, from = 8.0, to = 12.0)

    // @requirement(multiple-tracks/multi-clip-tracks/drag-changes-start-time)
    @Test
    fun aClipAfterAnotherClipStartsEarlierWhenDraggedLeftIntoTheGap() = assertDrop(alone = false, from = 10.0, to = 6.0)

    private fun assertDrop(
        alone: Boolean,
        from: Double,
        to: Double,
    ) {
        val dragged = clip(id = DRAGGED, start = from, duration = 3.0)
        val track = if (alone) foregroundTrack(TRACK, dragged) else foregroundTrack(TRACK, clip(id = A, start = 0.0), dragged)

        val (slot, shifted) = dropInto(track, dragged, desiredStart = to, pointerTime = to + 1)

        assertEquals("The start of the dropped clip", to.seconds, slot!!.dropStart)
        assertEquals("Clips that moved", emptyMap<Int, Any>(), shifted)
        val target = slot.toTarget(trackId = track.id, draggedDuration = dragged.rawDuration)
        val siblings = track.clips.filter { it.id != DRAGGED }
        assertFalse(
            "The drop counts as unmoved, so the commit skips it.",
            isUnmovedDrop(target, track.id, siblings, dragged, isBackgroundTrack = false),
        )
    }

    private companion object {
        const val TRACK = 100
        const val A = 1
        const val DRAGGED = 9
    }
}
