package ly.img.camera

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.img.camera.core.CameraConfiguration
import ly.img.camera.core.CameraResult
import ly.img.camera.core.Capture
import ly.img.camera.core.R
import ly.img.editor.core.ui.utils.formatForClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The video camera, with a stand-in capture source in place of the device camera. The source returns a copy of the
 * editor's test video for each clip, so these tests prove the session and what it returns, not the recorded picture or
 * sound.
 */
@RunWith(AndroidJUnit4::class)
class VideoRecordingTest {
    @get:Rule
    internal val camera = CameraScreenRule()

    // @requirement(video-recording/record-video/capture-video-clip)
    @Test
    fun aRecordedClipIsReturnedAsAVideoCapture() {
        camera.start()

        camera.recordClip(2.seconds)
        val result = camera.finishSession()

        val capture = (result as CameraResult.Captures).captures.single()
        val recording = (capture as Capture.Video).recording
        assertEquals("The capture is not the recorded clip.", Uri.fromFile(camera.source.files.single()), recording.videos.single().uri)
        assertEquals("The capture does not last as long as the clip.", 2.seconds, recording.duration)
        assertTrue("The clip's file is gone.", camera.source.files.single().isFile)
    }

    // @requirement(video-recording/recording-lifecycle/cancel-discards-captures)
    @Test
    fun closingAndConfirmingDeletesTheClipsAndReturnsNothing() {
        camera.start()
        camera.recordClip(2.seconds)
        camera.recordClip(1.seconds)

        camera.tap(camera.string(R.string.ly_img_camera_button_close))
        camera.tapText(camera.string(R.string.ly_img_camera_dialog_delete_recordings_button_confirm))

        camera.waitUntil("Closing kept the clips' files.") { camera.source.files.none(File::exists) }
        assertTrue("Closing did not end the camera.", camera.compose.activity.isFinishing)
        assertTrue("The session still holds captures.", camera.viewModel.recordingManager.state.captures.isEmpty())
    }

    // @requirement(video-recording/recording-lifecycle/backgrounding-keeps-footage)
    @Test
    fun goingToTheBackgroundWhileRecordingKeepsTheClip() {
        camera.start()
        camera.tapShutter()
        camera.source.record(3.seconds)

        camera.compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        camera.waitUntil("Going to the background did not end the clip.") {
            camera.viewModel.recordingManager.state.captures.size == 1
        }
        camera.compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        assertFalse("The clip still records in the background.", camera.source.isRecording)
        val recording = (camera.viewModel.recordingManager.state.captures.single() as Capture.Video).recording
        assertEquals("The kept clip is shorter than the footage.", 3.seconds, recording.duration)
        assertTrue("The kept clip has no file.", camera.source.files.single().isFile)
    }

    // @requirement(video-recording/camera-controls/default-controls-shown)
    @Test
    fun beforeRecordingTheCameraShowsItsControls() {
        camera.start()

        camera.compose.onNodeWithText("0:00").assertIsDisplayed()
        listOf(
            R.string.ly_img_camera_button_close,
            R.string.ly_img_camera_button_timer,
            R.string.ly_img_camera_button_toggle_flash,
            R.string.ly_img_camera_button_flip_camera,
        ).forEach { control ->
            camera.compose.onNodeWithContentDescription(camera.string(control)).assertIsDisplayed()
        }
        assertFalse("The flash starts on.", camera.viewModel.cameraState.cameraFlash)
    }

    // @requirement(video-recording/camera-controls/timecode-advances)
    @Test
    fun theTimecodeAdvancesWhileAClipRecords() {
        camera.start()
        camera.tapShutter()

        camera.compose.onNodeWithText("0:00").assertIsDisplayed()
        listOf(1, 3, 7).forEach { second ->
            camera.source.record(second.seconds + 500.milliseconds)
            camera.compose.waitForIdle()
            camera.compose.onNodeWithText("0:0$second").assertIsDisplayed()
        }
    }

    // @requirement(video-recording/camera-controls/settings-survive-backgrounding)
    @Test
    fun theTimerSurvivesTheBackground() {
        camera.start()
        camera.tap(camera.string(R.string.ly_img_camera_button_timer))
        camera.tapText(camera.string(R.string.ly_img_camera_timer_option_10))

        camera.compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        camera.compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        camera.compose.waitForIdle()

        camera.compose.onNodeWithText(camera.string(R.string.ly_img_camera_timer_option_10)).assertIsDisplayed()
        camera.tapShutter()
        assertFalse("The timer was lost: the clip started at once.", camera.source.isRecording)
    }

    // @requirement(video-recording/recording-configuration/max-duration-enforced)
    @Test
    fun theClipStopsAtTheMaximumDuration() {
        camera.start(CameraConfiguration(maxTotalDuration = 5.seconds))
        camera.tapShutter()

        camera.source.record(6.seconds)
        camera.waitUntil("The clip did not stop at the limit.") { camera.viewModel.recordingManager.state.captures.size == 1 }
        camera.compose.waitForIdle()
        camera.tapShutter()

        val recording = (camera.viewModel.recordingManager.state.captures.single() as Capture.Video).recording
        assertTrue("The clip ran on past the limit: ${recording.duration}", recording.duration < 5.5.seconds)

        assertEquals("The shutter started a clip after the limit.", 1, camera.source.startedClips)
        // The label draws its text twice, once as its shadow.
        camera.compose.onAllNodesWithText(
            camera.compose.activity.getString(R.string.ly_img_camera_label_recording_limit, 5.seconds.formatForClip()),
        ).onFirst().assertIsDisplayed()
    }

    // @requirement(video-recording/recording-configuration/max-duration-enforced)
    @Test
    fun withExceedingAllowedTheClipGoesOnPastTheMaximum() {
        camera.start(CameraConfiguration(maxTotalDuration = 5.seconds, allowExceedingMaxDuration = true))
        camera.tapShutter()

        camera.source.record(6.seconds)
        camera.compose.waitForIdle()

        assertTrue("The clip stopped at the limit.", camera.source.isRecording)
        camera.compose.onNodeWithText(" / 0:05").assertIsDisplayed()
    }
}
