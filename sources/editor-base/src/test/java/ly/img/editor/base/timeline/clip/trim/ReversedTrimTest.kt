package ly.img.editor.base.timeline.clip.trim

import ly.img.editor.base.timeline.clip.Clip
import ly.img.editor.base.timeline.clip.ClipType
import ly.img.editor.base.timeline.state.TransitionTrimCaps
import ly.img.editor.base.ui.BlockEvent
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/**
 * The video has 10s of source and plays at 2x, so the timeline holds 5s of it. The clip is 2s long from 7s with a 1s
 * trim offset, so 1s of source is before the trim start and 2s after the trim end. A reversed clip shows the trim end at
 * its leading edge and the trim start at its trailing edge.
 */
class ReversedTrimTest {
    private val forward = Clip(
        id = 1,
        clipType = ClipType.Video,
        timeOffset = 7.seconds,
        duration = 2.seconds,
        footageDuration = 10.seconds,
        playbackSpeed = 2f,
        allowsTrimming = true,
        trimOffset = 1.seconds,
    )
    private val reversed = forward.copy(isReversed = true)

    @Test
    fun `each edge of a forward clip hides the source on its side of the trim`() {
        assertEquals(1.seconds, hiddenAtLeadingEdge(forward))
        assertEquals(2.seconds, hiddenAtTrailingEdge(forward))
    }

    @Test
    fun `the leading edge of a reversed clip hides the source after the trim end`() {
        assertEquals(2.seconds, hiddenAtLeadingEdge(reversed))
        assertEquals(1.seconds, hiddenAtTrailingEdge(reversed))
    }

    @Test
    fun `the source after the trim end of a reversed clip leaves out the transition trims`() {
        // The trim length is 3s with the transition trims, so the trim ends at 4s and 1s of source follows it.
        val clip = reversed.copy(transitionTrimLead = 0.5.seconds, transitionTrimTail = 0.5.seconds)

        assertEquals(1.seconds, hiddenAtLeadingEdge(clip))
        assertEquals(1.seconds, hiddenAtTrailingEdge(clip))
    }

    // @requirement(reverse-video-and-audio/reverse-with-editing/trim-handles)
    @Test
    fun `a leading trim of a reversed clip keeps the trim offset`() {
        assertEquals(
            BlockEvent.OnUpdateTrim(trimOffset = 1.seconds, timeOffset = 7.5.seconds, duration = 1.5.seconds),
            leadingTrim(reversed, 1.5.seconds, TransitionTrimCaps()),
        )
    }

    @Test
    fun `a leading trim of a reversed clip extends to the source end`() {
        assertEquals(
            BlockEvent.OnUpdateTrim(trimOffset = 1.seconds, timeOffset = 5.seconds, duration = 4.seconds),
            leadingTrim(reversed, 4.seconds, TransitionTrimCaps()),
        )
    }

    // @requirement(reverse-video-and-audio/reverse-with-editing/trim-handles)
    @Test
    fun `a trailing trim of a reversed clip moves the trim start and keeps the trim end`() {
        assertEquals(
            BlockEvent.OnUpdateDuration(duration = 1.5.seconds, trimOffset = 1.5.seconds),
            trailingTrim(reversed, 1.5.seconds),
        )
    }

    @Test
    fun `a trailing trim of a reversed clip extends to the source start`() {
        assertEquals(
            BlockEvent.OnUpdateDuration(duration = 3.seconds, trimOffset = 0.seconds),
            trailingTrim(reversed, 3.seconds),
        )
    }

    @Test
    fun `a trailing trim of a forward clip keeps the trim offset`() {
        assertEquals(BlockEvent.OnUpdateDuration(duration = 1.5.seconds), trailingTrim(forward, 1.5.seconds))
    }

    @Test
    fun `a reversed clip whose trim length does not follow its duration keeps the forward trims`() {
        // A GIF is an image clip with a video fill: a trim writes no trim length, so a moved trim offset moves its trim end.
        val gif = reversed.copy(clipType = ClipType.Image, footageDuration = null)

        assertEquals(
            BlockEvent.OnUpdateTrim(trimOffset = 1.5.seconds, timeOffset = 7.5.seconds, duration = 1.5.seconds),
            leadingTrim(gif, 1.5.seconds, TransitionTrimCaps()),
        )
        assertEquals(BlockEvent.OnUpdateDuration(duration = 1.5.seconds), trailingTrim(gif, 1.5.seconds))
    }
}
