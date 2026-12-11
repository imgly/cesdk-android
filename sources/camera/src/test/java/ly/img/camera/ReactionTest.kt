package ly.img.camera

import android.graphics.RectF
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.img.camera.core.CameraLayoutMode
import ly.img.camera.core.CameraMode
import ly.img.camera.core.CameraResult
import ly.img.camera.core.Capture
import ly.img.camera.core.R
import ly.img.camera.util.SingleEvent
import ly.img.engine.DesignBlock
import ly.img.engine.FillType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.time.Duration.Companion.seconds

/**
 * Reaction sessions, with a stand-in capture source in place of the device camera. The base video is the editor's 5 s
 * test video, which the engine loads on the JVM; each reaction clip is a copy of it. The preview has no camera picture,
 * so these tests prove the base video, the layout and the clips, not the live feed.
 */
@RunWith(AndroidJUnit4::class)
class ReactionTest {
    @get:Rule
    internal val camera = CameraScreenRule()

    private val baseVideo = Uri.fromFile(File(checkNotNull(System.getenv(StandInCaptureSource.TEST_VIDEO))))

    /**
     * The JVM has no camera picture, so the live half is the block of the camera's pixel stream fill. That block shows
     * with the first camera frame, which never comes here.
     */
    // @requirement(reactions/reaction-session/split-preview-shows-both-feeds)
    // @mutation(LayoutState.kt::Vertical: both feeds get the top half) verified:2026-12-10
    @Test
    fun theSessionShowsTheBaseVideoInOneHalfAndTheCameraInTheOther() {
        startReaction()
        val engine = camera.viewModel.engine
        val base = engine.block.findByName(CameraViewModel.RECT2_NAME).single()
        val live = engine.block.findByName(LIVE_FEED_NAME).single()
        val page = requireNotNull(engine.block.getParent(base))
        val frameOf = { block: DesignBlock ->
            RectF(
                engine.block.getPositionX(block),
                engine.block.getPositionY(block),
                engine.block.getPositionX(block) + engine.block.getWidth(block),
                engine.block.getPositionY(block) + engine.block.getHeight(block),
            )
        }

        assertEquals("The base video", baseVideo.toString(), engine.block.getString(baseFill(), "fill/video/fileURI"))
        assertEquals("The live half", FillType.PixelStream.key, engine.block.getType(requireNotNull(engine.block.getFill(live))))
        assertTrue("The base video is hidden.", engine.block.isVisible(base))
        val pageArea = engine.block.getWidth(page) * engine.block.getHeight(page)
        listOf(base, live).forEach { half ->
            val frame = frameOf(half)
            assertEquals("The area of ${engine.block.getName(half)}", pageArea / 2, frame.width() * frame.height(), pageArea * 0.01F)
        }
        assertFalse("The two halves overlap.", RectF(frameOf(base)).intersect(frameOf(live)))
    }

    // @requirement(reactions/reaction-session/base-video-plays-only-while-recording)
    @Test
    fun theBaseVideoPlaysOnlyWhileAClipRecords() {
        startReaction()
        assertFalse("The base video plays before recording.", isBasePlaying())

        camera.tapShutter()
        camera.source.record(1.seconds)
        camera.compose.waitForIdle()
        assertTrue("The base video does not play while the clip records.", isBasePlaying())

        camera.tapShutter()
        camera.waitUntil("The clip did not end.") { camera.viewModel.recordingManager.state.captures.size == 1 }
        camera.compose.waitForIdle()
        assertFalse("The base video plays on after the clip.", isBasePlaying())
    }

    // @requirement(reactions/reaction-session/result-pairs-base-video-and-clips)
    @Test
    fun theResultPairsTheBaseVideoWithOneRecordingPerClip() {
        startReaction()

        camera.recordClip(1.seconds)
        camera.recordClip(2.seconds)
        val result = camera.finishSession() as CameraResult.Reaction

        assertEquals("The result has another base video.", baseVideo, result.video.uri)
        assertEquals("The base video is not in the top half.", top, result.video.rect)
        assertEquals(
            "The result does not hold one recording per clip, in order.",
            camera.source.files.map(Uri::fromFile),
            result.reaction.map { it.videos.single().uri },
        )
        assertEquals(listOf(1.seconds, 2.seconds), result.reaction.map { it.duration })
        result.reaction.forEach { assertEquals("A clip is not in the bottom half.", bottom, it.videos.single().rect) }
    }

    // @requirement(reactions/reaction-layout/layout-arranges-feeds)
    @Test
    fun theLayoutControlArrangesTheHalvesAndTheClipsFollowIt() {
        startReaction()

        selectLayout(R.string.ly_img_camera_layout_option_horizontal)
        camera.recordClip(1.seconds)

        assertEquals("A horizontal clip is not in the right half.", right, lastClipRect())

        // Discarding the clip opens the layout again, so the same session also checks the vertical option.
        camera.tap(camera.string(R.string.ly_img_camera_button_delete_last_recording))
        camera.tapText(camera.string(R.string.ly_img_camera_dialog_delete_last_recording_button_confirm))
        selectLayout(R.string.ly_img_camera_layout_option_vertical)
        camera.recordClip(1.seconds)
        assertEquals("A vertical clip is not in the bottom half.", bottom, lastClipRect())
    }

    // @requirement(reactions/reaction-layout/layout-defaults-to-vertical)
    @Test
    fun aSessionWithoutALayoutOpensVertical() {
        startReaction(CameraMode.Reaction(video = baseVideo))

        camera.recordClip(1.seconds)

        assertEquals("The default layout does not put the clip in the bottom half.", bottom, lastClipRect())
        assertEquals("The base video is not in the top half.", top, (camera.finishSession() as CameraResult.Reaction).video.rect)
    }

    // @requirement(reactions/reaction-layout/positions-swappable)
    @Test
    fun swapPutsTheClipWhereTheBaseVideoWas() {
        startReaction()

        camera.tap(camera.string(R.string.ly_img_camera_button_swap_positions))
        camera.recordClip(1.seconds)

        assertEquals("A swapped clip is not in the top half.", top, lastClipRect())
        assertEquals(
            "The swapped base video is not in the bottom half.",
            bottom,
            (camera.finishSession() as CameraResult.Reaction).video.rect,
        )
    }

    // @requirement(reactions/reaction-layout/positions-swappable)
    @Test
    fun aSessionCanStartSwapped() {
        startReaction(CameraMode.Reaction(video = baseVideo, positionsSwapped = true))

        camera.recordClip(1.seconds)

        assertEquals("A session launched swapped does not put the clip in the top half.", top, lastClipRect())
    }

    // @requirement(reactions/reaction-layout/arrangement-locked-once-recording-starts)
    @Test
    fun afterTheFirstClipTheLayoutAndSwapAreLocked() {
        startReaction()
        camera.compose.onNodeWithContentDescription(camera.string(R.string.ly_img_camera_button_swap_positions)).assertIsDisplayed()

        camera.recordClip(1.seconds)

        assertTrue("Swap is still offered.", nodesWithDescription(R.string.ly_img_camera_button_swap_positions).isEmpty())
        camera.tap(camera.string(R.string.ly_img_camera_button_reaction))
        assertTrue(
            "The layout menu still opens.",
            camera.compose.onAllNodesWithText(camera.string(R.string.ly_img_camera_layout_option_horizontal))
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    // @requirement(reactions/reaction-layout/arrangement-reselectable-after-discarding-all-clips)
    @Test
    fun discardingEveryClipOpensTheLayoutAgain() {
        startReaction()
        camera.recordClip(1.seconds)

        camera.tap(camera.string(R.string.ly_img_camera_button_delete_last_recording))
        camera.tapText(camera.string(R.string.ly_img_camera_dialog_delete_last_recording_button_confirm))
        camera.compose.onNodeWithContentDescription(camera.string(R.string.ly_img_camera_button_swap_positions)).assertIsDisplayed()
        selectLayout(R.string.ly_img_camera_layout_option_horizontal)
        camera.recordClip(1.seconds)

        assertEquals("The clip after the change does not use the new layout.", right, lastClipRect())
    }

    // @requirement(reactions/reaction-layout/arrangement-survives-backgrounding)
    @Test
    fun theLayoutSurvivesTheBackground() {
        startReaction()
        selectLayout(R.string.ly_img_camera_layout_option_horizontal)

        camera.compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        camera.compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        camera.compose.waitForIdle()
        camera.recordClip(1.seconds)

        assertEquals("The layout was lost in the background.", right, lastClipRect())
    }

    // @requirement(reactions/reaction-duration-budget/capped-at-base-video-duration)
    @Test
    fun recordingStopsAtTheBaseVideosDuration() {
        startReaction()
        camera.recordClip(2.seconds)
        camera.tapShutter()

        camera.source.record(4.seconds)
        camera.waitUntil("The clip did not stop at the base video's end.") {
            camera.viewModel.recordingManager.state.captures.size == 2
        }
        camera.compose.waitForIdle()
        camera.tapShutter()

        val total = camera.viewModel.recordingManager.state.totalRecordedDuration
        assertTrue("The clips run past the base video: $total", total < 5.5.seconds)
        assertTrue("The camera is not at its limit.", camera.viewModel.recordingManager.state.hasReachedMaxDuration)
        assertEquals("The shutter started a clip past the limit.", 2, camera.source.startedClips)
    }

    // @requirement(reactions/reaction-duration-budget/timecode-counts-against-base-duration)
    @Test
    fun theTimecodeShowsTheTotalAgainstTheBaseVideo() {
        startReaction()
        camera.compose.onNodeWithText(" / 0:05").assertIsDisplayed()
        camera.compose.onNodeWithText("0:00").assertIsDisplayed()

        camera.recordClip(2.seconds)

        camera.compose.onNodeWithText("0:02").assertIsDisplayed()
        camera.compose.onNodeWithText(" / 0:05").assertIsDisplayed()
    }

    // @requirement(reactions/reaction-duration-budget/discarding-a-clip-frees-its-time)
    @Test
    fun discardingTheLastClipRewindsTheBaseVideoAndFreesItsTime() {
        startReaction()
        camera.recordClip(2.seconds)
        camera.tapShutter()
        camera.source.record(4.seconds)
        camera.waitUntil("The clip did not stop at the base video's end.") {
            camera.viewModel.recordingManager.state.captures.size == 2
        }
        assertTrue("The camera is not at its limit.", camera.viewModel.recordingManager.state.hasReachedMaxDuration)

        camera.tap(camera.string(R.string.ly_img_camera_button_delete_last_recording))
        camera.tapText(camera.string(R.string.ly_img_camera_dialog_delete_last_recording_button_confirm))

        assertEquals(2.seconds, camera.viewModel.recordingManager.state.totalRecordedDuration)
        val playbackTime = camera.viewModel.engine.block.getPlaybackTime(baseFill())
        assertEquals("The base video is not at the remaining total.", 2.0, playbackTime, 0.01)
        assertFalse("The freed time is not back in the budget.", camera.viewModel.recordingManager.state.hasReachedMaxDuration)
        camera.recordClip(1.seconds)
        assertEquals(2, camera.viewModel.recordingManager.state.captures.size)
    }

    // @requirement(reactions/reaction-session/unloadable-base-video-reports-error)
    @Test
    fun aBaseVideoThatDoesNotLoadEndsTheSession() {
        val missing = Uri.fromFile(File(camera.compose.activity.filesDir, "missing.mp4"))

        camera.start(mode = CameraMode.Reaction(video = missing), awaitReady = false)

        assertEquals(SingleEvent.ErrorLoadingVideo, camera.nextEvent("The camera did not report the load failure."))
        camera.tapShutter()
        assertEquals("The camera records against a missing base video.", 0, camera.source.startedClips)
    }

    private fun startReaction(mode: CameraMode = CameraMode.Reaction(video = baseVideo, cameraLayoutMode = CameraLayoutMode.Vertical)) {
        camera.start(mode = mode)
        camera.compose.onAllNodesWithText(" / 0:05").onFirst().assertExists()
    }

    private fun selectLayout(option: Int) {
        camera.tap(camera.string(R.string.ly_img_camera_button_reaction))
        camera.tapText(camera.string(option))
    }

    private fun lastClipRect(): RectF {
        val capture = camera.viewModel.recordingManager.state.captures.last() as Capture.Video
        return capture.recording.videos.single().rect
    }

    private fun nodesWithDescription(id: Int) = camera.compose.onAllNodesWithContentDescription(camera.string(id)).fetchSemanticsNodes()

    private fun baseFill(): DesignBlock {
        val engine = camera.viewModel.engine
        return requireNotNull(engine.block.getFill(engine.block.findByName(CameraViewModel.RECT2_NAME).single()))
    }

    private fun isBasePlaying() = camera.viewModel.engine.block.isPlaying(baseFill())

    private companion object {
        val top = RectF(0f, 0f, 1080f, 960f)
        val bottom = RectF(0f, 960f, 1080f, 1920f)
        val right = RectF(540f, 0f, 1080f, 1920f)
        const val LIVE_FEED_NAME = "Rect"
    }
}
