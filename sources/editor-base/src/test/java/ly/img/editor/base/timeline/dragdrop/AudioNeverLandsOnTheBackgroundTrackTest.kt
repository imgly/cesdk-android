package ly.img.editor.base.timeline.dragdrop

import ly.img.editor.base.timeline.clip.ClipType
import ly.img.editor.base.timeline.track.Track
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * An audio clip on an audio track of two clips, a row from 100 px to 140 px, is dragged onto the background row, from
 * 300 px to 360 px. The background track does not accept audio, so the drop resolves to a new audio track instead.
 */
class AudioNeverLandsOnTheBackgroundTrackTest {
    // @requirement(multiple-tracks/background-track/audio-not-background)
    @Test
    fun anAudioClipDroppedOnTheBackgroundRowDoesNotLandOnTheBackgroundTrack() {
        val audio = foregroundTrack(30, clip(id = 1, start = 0.0, type = ClipType.Audio), clip(id = 2, start = 5.0, type = ClipType.Audio))

        val zone = resolveDropZone(
            pointerY = 330f,
            sourceTrackId = audio.id,
            draggedClipType = ClipType.Audio,
            backgroundTrack = Track.background(),
            backgroundFrame = BACKGROUND_FRAME,
            captionFrame = null,
            sortedCandidates = listOf(candidate(audio, tracksIndex = 0, top = 100f, bottom = 140f)),
        )

        assertEquals("The drop zone", DropZone.NewTrack(insertAt = 1), zone)
    }
}
