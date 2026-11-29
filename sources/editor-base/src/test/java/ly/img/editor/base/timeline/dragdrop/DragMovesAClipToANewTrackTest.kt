package ly.img.editor.base.timeline.dragdrop

import ly.img.editor.base.timeline.track.Track
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * A clip of a track of three clips, the row from 50 px to 90 px between two other overlay rows, is dragged into the
 * space above its row, below it, or above every row. Each drop resolves to a new track at that place.
 */
class DragMovesAClipToANewTrackTest {
    private val upper = foregroundTrack(10, clip(id = 4, start = 0.0))
    private val source = foregroundTrack(20, clip(id = 1, start = 0.0), clip(id = 2, start = 5.0), clip(id = 3, start = 10.0))
    private val lower = foregroundTrack(30, clip(id = 5, start = 0.0))

    // @requirement(multiple-tracks/moving-clips-between-tracks/move-to-new-track)
    @Test
    fun aDropBetweenItsRowAndTheRowAboveLandsOnANewTrackThere() = assertNewTrack(pointerY = 45f, insertAt = 1)

    // @requirement(multiple-tracks/moving-clips-between-tracks/move-to-new-track)
    @Test
    fun aDropBetweenItsRowAndTheRowBelowLandsOnANewTrackThere() = assertNewTrack(pointerY = 95f, insertAt = 2)

    // @requirement(multiple-tracks/moving-clips-between-tracks/move-to-new-track)
    @Test
    fun aDropAboveEveryRowLandsOnANewTopTrack() = assertNewTrack(pointerY = -10f, insertAt = 0)

    private fun assertNewTrack(
        pointerY: Float,
        insertAt: Int,
    ) {
        val zone = resolveDropZone(
            pointerY = pointerY,
            sourceTrackId = source.id,
            draggedClipType = source.clips[1].clipType,
            backgroundTrack = Track.background(),
            backgroundFrame = BACKGROUND_FRAME,
            captionFrame = null,
            sortedCandidates = listOf(upper, source, lower).mapIndexed { index, track ->
                candidate(track, tracksIndex = index, top = index * 50f, bottom = index * 50f + 40f)
            },
        )

        assertEquals("The drop zone", DropZone.NewTrack(insertAt = insertAt), zone)
    }
}
