package ly.img.camera

import android.net.Uri
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.img.camera.core.CameraResult
import ly.img.camera.core.Capture
import ly.img.camera.core.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.seconds

/**
 * A session of several takes, with a stand-in capture source in place of the device camera. Each take is a copy of the
 * editor's test video.
 */
@RunWith(AndroidJUnit4::class)
class MultipleClipsTest {
    @get:Rule
    internal val camera = CameraScreenRule()

    // @requirement(record-multiple-clips/multi-take-session/captures-stack-up)
    @Test
    fun eachTakeIsACaptureOfTheSessionInOrder() {
        camera.start()

        listOf(1, 2, 3).forEach { camera.recordClip(it.seconds) }
        val result = camera.finishSession()

        val recordings = (result as CameraResult.Captures).captures.map { (it as Capture.Video).recording }
        assertEquals(
            "The session did not return one recording per take, in order.",
            camera.source.files.map(Uri::fromFile),
            recordings.map { it.videos.single().uri },
        )
        assertEquals(listOf(1.seconds, 2.seconds, 3.seconds), recordings.map { it.duration })
    }

    // @requirement(record-multiple-clips/manage-takes/delete-last-recording)
    @Test
    fun confirmingTheDeleteRemovesTheLastTake() {
        camera.start()
        camera.recordClip(1.seconds)
        camera.recordClip(2.seconds)
        val (first, last) = camera.source.files

        camera.tap(camera.string(R.string.ly_img_camera_button_delete_last_recording))
        camera.compose.onNodeWithText(camera.string(R.string.ly_img_camera_dialog_delete_last_recording_title)).assertExists()
        camera.tapText(camera.string(R.string.ly_img_camera_dialog_delete_last_recording_button_confirm))

        camera.waitUntil("The deleted take's file is still there.") { !last.exists() }
        assertTrue(first.exists())
        val result = camera.finishSession()
        val captures = (result as CameraResult.Captures).captures
        assertEquals(
            "The session still returns the deleted take.",
            listOf(Uri.fromFile(first)),
            captures.map { (it as Capture.Video).recording.videos.single().uri },
        )
    }

    // @requirement(record-multiple-clips/manage-takes/cancel-delete-keeps-recording)
    @Test
    fun cancellingTheDeleteKeepsTheLastTake() {
        camera.start()
        camera.recordClip(1.seconds)
        camera.recordClip(2.seconds)

        camera.tap(camera.string(R.string.ly_img_camera_button_delete_last_recording))
        camera.tapText(camera.string(R.string.ly_img_camera_dialog_delete_last_recording_button_dismiss))

        assertEquals("Cancelling removed a take.", 2, camera.viewModel.recordingManager.state.captures.size)
        assertTrue(camera.source.files.all { it.exists() })
        assertFalse(
            "The dialog is still open.",
            camera.compose.onAllNodesWithText(camera.string(R.string.ly_img_camera_dialog_delete_last_recording_title))
                .fetchSemanticsNodes().isNotEmpty(),
        )
        camera.tap(camera.string(R.string.ly_img_camera_button_delete_last_recording))
        camera.tapText(camera.string(R.string.ly_img_camera_dialog_delete_last_recording_button_confirm))
        assertEquals("The kept take can no longer be deleted.", 1, camera.viewModel.recordingManager.state.captures.size)
    }
}
