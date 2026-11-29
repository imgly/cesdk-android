package ly.img.editor.base.timeline.dragdrop

import ly.img.editor.base.timeline.clip.ClipType
import ly.img.editor.base.timeline.track.Track
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * The timeline shows two visual tracks, rows from 0 px to 40 px and from 50 px to 90 px, above two audio tracks, rows
 * from 100 px to 140 px and from 150 px to 190 px, and the background row from 300 px to 360 px. An audio clip of the
 * first audio track, which holds two clips, is dragged onto a visual row, above every row, or onto the background row.
 * The drag store offers only the audio tracks as candidates, so the drop never reaches a visual track or the
 * background track, and a new track lands below the visual tracks.
 */
class AudioDragStaysBelowTheVisualTracksTest {
    private val dragged = clip(id = 1, start = 0.0, type = ClipType.Audio)
    private val firstAudio = foregroundTrack(30, dragged, clip(id = 2, start = 5.0, type = ClipType.Audio))
    private val secondAudio = foregroundTrack(40, clip(id = 3, start = 0.0, type = ClipType.Audio))
    private val tracks = listOf(
        foregroundTrack(10, clip(id = 4, start = 0.0)),
        foregroundTrack(20, clip(id = 5, start = 0.0, type = ClipType.Image)),
        firstAudio,
        secondAudio,
    )

    // @requirement(multiple-tracks/track-structure/audio-kept-below-visual-tracks)
    @Test
    fun anAudioClipDroppedOnAVisualRowLandsOnANewTrackBelowTheVisualTracks() =
        assertEquals("The drop zone", DropZone.NewTrack(insertAt = 2), drop(pointerY = 60f))

    // @requirement(multiple-tracks/track-structure/audio-kept-below-visual-tracks)
    @Test
    fun anAudioClipDroppedAboveEveryRowLandsOnANewTrackBelowTheVisualTracks() =
        assertEquals("The drop zone", DropZone.NewTrack(insertAt = 2), drop(pointerY = -20f))

    // @requirement(multiple-tracks/track-structure/audio-kept-below-visual-tracks)
    @Test
    fun anAudioClipDroppedOnTheBackgroundRowLandsOnANewTrackBelowTheAudioTracks() =
        assertEquals("The drop zone", DropZone.NewTrack(insertAt = 4), drop(pointerY = 330f))

    // @requirement(multiple-tracks/track-structure/audio-kept-below-visual-tracks)
    @Test
    fun aNewAudioTrackFromADropGoesBeforeTheFirstAudioAmongThePageChildren() {
        // The data source puts a later visual page child higher, and a later audio page child lower.
        val pageChildren = listOf(BACKGROUND, 20, 10, 30, 40)

        val pageIndex = resolveAnchorPageIndex(
            dragged = dragged,
            tracks = tracks,
            pageChildren = pageChildren,
            insertAt = 2,
            isAudioBlock = { it == 30 || it == 40 },
            isBackgroundTrack = { it == BACKGROUND },
            isCaptionTrack = { false },
        )

        assertEquals("The page index of the new track", pageChildren.indexOf(30), pageIndex)
    }

    private fun drop(pointerY: Float): DropZone? = resolveDropZone(
        pointerY = pointerY,
        sourceTrackId = firstAudio.id,
        draggedClipType = ClipType.Audio,
        backgroundTrack = Track.background(),
        backgroundFrame = BACKGROUND_FRAME,
        captionFrame = null,
        sortedCandidates = candidatesFor(tracks, dragged),
    )

    private companion object {
        const val BACKGROUND = 99
    }
}
