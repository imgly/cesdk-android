package ly.img.editor.base.timeline.dragdrop

import ly.img.editor.base.timeline.clip.ClipType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * The background track holds three 5 s clips, A, B and C, back to back from 0 s. A clip dragged left or right along
 * the background row takes the slot at the pointer and the other clips pack around it. The first clip dragged further
 * left and the last clip dragged further right keep their slot, so the drop is the unmoved drop that the commit skips.
 */
class DragReordersTheBackgroundClipsTest {
    private val a = clip(id = A, start = 0.0, type = ClipType.Image, inBackground = true)
    private val b = clip(id = B, start = 5.0, type = ClipType.Image, inBackground = true)
    private val c = clip(id = C, start = 10.0, type = ClipType.Image, inBackground = true)
    private val background = backgroundTrack(a, b, c)

    // @requirement(multiple-tracks/background-track/reorder-background-clips)
    @Test
    fun theLastClipDraggedLeftToTheStartBecomesTheFirstClip() {
        val (slot, shifted) = dropInto(background, c, desiredStart = 0.0, pointerTime = 1.0)

        assertEquals("The background slot", 0, slot!!.insertIndex)
        assertEquals("The start of the dropped clip", 0.seconds, slot.dropStart)
        assertEquals("The clips after the drop", mapOf(A to 5.seconds, B to 10.seconds), shifted)
    }

    // @requirement(multiple-tracks/background-track/reorder-background-clips)
    @Test
    fun theFirstClipDraggedRightPastTheSecondClipBecomesTheSecondClip() {
        val (slot, shifted) = dropInto(background, a, desiredStart = 6.0, pointerTime = 8.0)

        assertEquals("The background slot", 1, slot!!.insertIndex)
        assertEquals("The start of the dropped clip", 5.seconds, slot.dropStart)
        assertEquals("The clips that moved", mapOf(B to 0.seconds), shifted)
    }

    // @requirement(multiple-tracks/background-track/reorder-background-clips)
    @Test
    fun theFirstClipDraggedFurtherLeftKeepsItsSlot() = assertUnmoved(a, desiredStart = -4.0, pointerTime = -3.0)

    // @requirement(multiple-tracks/background-track/reorder-background-clips)
    @Test
    fun theLastClipDraggedFurtherRightKeepsItsSlot() = assertUnmoved(c, desiredStart = 30.0, pointerTime = 31.0)

    private fun assertUnmoved(
        dragged: ly.img.editor.base.timeline.clip.Clip,
        desiredStart: Double,
        pointerTime: Double,
    ) {
        val (slot, _) = dropInto(background, dragged, desiredStart = desiredStart, pointerTime = pointerTime)

        val target = slot!!.toTarget(trackId = background.id, draggedDuration = dragged.rawDuration)
        assertTrue(
            "The drop moves the clip to $target.",
            isUnmovedDrop(target, background.id, background.clips.filter { it.id != dragged.id }, dragged, isBackgroundTrack = true),
        )
    }

    private companion object {
        const val A = 1
        const val B = 2
        const val C = 3
    }
}
