package ly.img.editor.base.timeline.dragdrop

import ly.img.editor.base.timeline.clip.ClipType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A JVM test of the video timeline's drop decision, with no editor or engine.
 * A background clip is dragged up or down inside the background row, from 300 px to 360 px, or below it, with an
 * overlay track above. Every such drop resolves to the background track itself, so the background track gets no
 * second row.
 */
class BackgroundTrackStaysOneRowTest {
    // @requirement(multiple-tracks/background-track/background-track-single-row)
    @Test
    fun aDropAtTheTopOfTheBackgroundRowStaysOnTheBackgroundTrack() = assertBackground(pointerY = 301f)

    // @requirement(multiple-tracks/background-track/background-track-single-row)
    @Test
    fun aDropAtTheBottomOfTheBackgroundRowStaysOnTheBackgroundTrack() = assertBackground(pointerY = 359f)

    // @requirement(multiple-tracks/background-track/background-track-single-row)
    @Test
    fun aDropBelowTheBackgroundRowStaysOnTheBackgroundTrack() = assertBackground(pointerY = 420f)

    private fun assertBackground(pointerY: Float) {
        val background = backgroundTrack(
            clip(id = 1, start = 0.0, type = ClipType.Image, inBackground = true),
            clip(id = 2, start = 5.0, type = ClipType.Image, inBackground = true),
        )
        val overlay = foregroundTrack(10, clip(id = 3, start = 0.0))

        val zone = resolveDropZone(
            pointerY = pointerY,
            sourceTrackId = background.id,
            draggedClipType = ClipType.Image,
            backgroundTrack = background,
            backgroundFrame = BACKGROUND_FRAME,
            captionFrame = null,
            sortedCandidates = listOf(candidate(overlay, tracksIndex = 0, top = 200f, bottom = 240f)),
        )

        assertEquals("The drop zone", DropZone.ExistingTrack(background), zone)
    }
}
