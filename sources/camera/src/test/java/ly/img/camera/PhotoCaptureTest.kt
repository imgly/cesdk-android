package ly.img.camera

import android.net.Uri
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ly.img.camera.core.CameraConfiguration
import ly.img.camera.core.CameraResult
import ly.img.camera.core.Capture
import ly.img.camera.core.CaptureCount
import ly.img.camera.core.CaptureType
import ly.img.camera.core.R
import ly.img.camera.record.RecordingManager
import ly.img.camera.util.SingleEvent
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.time.Duration.Companion.seconds

/**
 * Photo sessions, with a stand-in capture source in place of the device camera. Each photo is a small JPEG that the
 * stand-in writes. The preview has no camera picture, so these tests prove the shutter, the photo preview, the files and
 * the result, not the image that a lens takes.
 */
@RunWith(AndroidJUnit4::class)
class PhotoCaptureTest {
    @get:Rule
    internal val camera = CameraScreenRule()

    // @requirement(photo-capturing/capture-photo/shutter-captures-photo)
    // @mutation(CameraDock.kt::CameraDock: the photo shutter records a clip instead of taking a photo)
    @Test
    fun theShutterReturnsTheJpegAsAPhotoCapture() {
        camera.start(CameraConfiguration(captureType = CaptureType.Photo))

        takePhoto()
        camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
        val captures = (camera.finishSession() as CameraResult.Captures).captures

        val photo = captures.single() as Capture.Photo
        assertEquals("The result does not point to the shot's file.", Uri.fromFile(camera.source.photos.single()), photo.uri)
        val bytes = File(checkNotNull(photo.uri.path)).readBytes()
        assertTrue("The returned file is not a JPEG.", bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte())
        assertEquals("A photo session started a clip.", 0, camera.source.startedClips)
    }

    // @requirement(photo-capturing/capture-photo/mixed-mode-toggle)
    // @mutation(CameraViewModel.kt::selectActiveMixedSubMode: the toggle does not change the sub-mode)
    @Test
    fun theToggleSwitchesTheShutterAndTheResultKeepsTheCaptureOrder() {
        camera.start(CameraConfiguration(captureType = CaptureType.Mixed))

        takePhoto()
        camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
        camera.tap(camera.string(R.string.ly_img_camera_button_video_mode))
        camera.recordClip(1.seconds)
        camera.tap(camera.string(R.string.ly_img_camera_button_photo_mode))
        takePhoto()
        camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
        val captures = (camera.finishSession() as CameraResult.Captures).captures

        val (first, second) = camera.source.photos.map(Uri::fromFile)
        val clip = Uri.fromFile(camera.source.files.single())
        assertEquals(
            "The result does not hold the photo, the clip and the photo in capture order.",
            listOf(first, clip, second),
            captures.map {
                when (it) {
                    is Capture.Photo -> it.uri
                    is Capture.Video -> it.recording.videos.single().uri
                }
            },
        )
        assertTrue(captures[1] is Capture.Video)
    }

    // @requirement(photo-capturing/photo-session-shape/single-shot-finishes-session)
    // @mutation(CameraViewModel.kt::init: the single-shot branch is never taken)
    @Test
    fun aSingleShotSessionEndsWhenThePhotoIsConfirmed() {
        camera.start(CameraConfiguration(captureType = CaptureType.Photo, captureCount = CaptureCount.Single))
        var event: SingleEvent? = null
        val collector = CoroutineScope(Dispatchers.Main.immediate).launch { event = camera.viewModel.uiEvent.first() }
        try {
            takePhoto()
            camera.compose.waitForIdle()
            assertNull("The session ended before the photo was confirmed.", event)

            camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
            camera.waitUntil("Done did not end the single-shot session.") { event != null }
        } finally {
            collector.cancel()
        }

        assertEquals(SingleEvent.FinishCapturing, event)
        val captures = (camera.viewModel.getResult() as CameraResult.Captures).captures
        assertEquals(listOf(Uri.fromFile(camera.source.photos.single())), captures.map { (it as Capture.Photo).uri })
        assertTrue(
            "A single-shot session offers Continue.",
            camera.compose.onAllNodesWithContentDescription(camera.string(R.string.ly_img_camera_button_continue))
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    // @requirement(photo-capturing/photo-session-shape/preview-confirms-or-discards-shot)
    // @mutation(CameraViewModel.kt::discardPhotoPreview: Back does not delete the discarded file)
    @Test
    fun thePreviewKeepsTheConfirmedShotAndDeletesTheDiscardedOne() {
        camera.start(CameraConfiguration(captureType = CaptureType.Photo))

        takePhoto()
        val discarded = camera.source.photos.single()
        assertTrue("The shot did not open the preview.", camera.viewModel.previewingPhotoUri != null)
        camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_back))
        camera.waitUntil("The discarded photo's file is still there.") { !discarded.exists() }
        assertNull("Back did not close the preview.", camera.viewModel.previewingPhotoUri)
        assertTrue("The discarded photo joined the session.", camera.viewModel.recordingManager.state.captures.isEmpty())
        camera.compose.onNodeWithContentDescription(camera.string(R.string.ly_img_camera_button_shutter)).assertIsEnabled()

        takePhoto()
        val kept = camera.source.photos.last()
        camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
        assertNull("Done did not close the preview.", camera.viewModel.previewingPhotoUri)
        assertEquals(
            "Done did not add the photo to the session.",
            listOf(Uri.fromFile(kept)),
            camera.viewModel.recordingManager.state.captures.map { (it as Capture.Photo).uri },
        )
        assertTrue(kept.exists())
    }

    // @requirement(photo-capturing/photo-session-shape/preview-can-be-skipped)
    // @mutation(CameraViewModel.kt::capturePhoto: the preview always shows)
    @Test
    fun withoutThePreviewEachShotJoinsTheSessionAtOnce() {
        camera.start(CameraConfiguration(captureType = CaptureType.Photo, showsPhotoPreview = false))

        takePhoto()
        assertEquals("The first shot did not join the session.", 1, camera.viewModel.recordingManager.state.captures.size)
        assertNoPreview()
        takePhoto()
        assertEquals("The second shot did not join the session.", 2, camera.viewModel.recordingManager.state.captures.size)
        assertNoPreview()

        val captures = (camera.finishSession() as CameraResult.Captures).captures
        assertEquals(camera.source.photos.map(Uri::fromFile), captures.map { (it as Capture.Photo).uri })
    }

    // @requirement(photo-capturing/photo-result-contract/photo-file-and-clip-duration)
    // @mutation(CameraConfiguration.kt::CameraConfiguration: the default photoClipDuration is 3 s)
    @Test
    fun aPhotoCarriesItsFileAndFiveSecondsByDefault() {
        camera.start(CameraConfiguration(captureType = CaptureType.Photo))

        takePhoto()
        val written = camera.source.photos.single().readBytes()
        camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
        val photo = (camera.finishSession() as CameraResult.Captures).captures.single() as Capture.Photo

        assertEquals("The photo does not point to its file.", Uri.fromFile(camera.source.photos.single()), photo.uri)
        assertEquals("The default clip duration is not 5 s.", 5.seconds, photo.clipDuration)
        assertArrayEquals("The clip duration changed the image data.", written, File(checkNotNull(photo.uri.path)).readBytes())
    }

    // @requirement(photo-capturing/photo-result-contract/photo-file-and-clip-duration)
    // @mutation(RecordingManager.kt::addPhoto: the configured photoClipDuration is ignored)
    @Test
    fun aPhotoCarriesTheConfiguredClipDuration() {
        camera.start(CameraConfiguration(captureType = CaptureType.Photo, photoClipDuration = 2.seconds))

        takePhoto()
        val written = camera.source.photos.single().readBytes()
        camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
        val photo = (camera.finishSession() as CameraResult.Captures).captures.single() as Capture.Photo

        assertEquals("The photo does not carry the configured clip duration.", 2.seconds, photo.clipDuration)
        assertArrayEquals("The clip duration changed the image data.", written, File(checkNotNull(photo.uri.path)).readBytes())
    }

    // @requirement(photo-capturing/photo-result-contract/cancelled-session-returns-no-photos)
    // @mutation(RecordingManager.kt::deleteSingleCapture: a reset keeps the photo files)
    @Test
    fun leavingTheSessionDeletesItsPhotosAndReturnsNoResult() {
        camera.start(CameraConfiguration(captureType = CaptureType.Photo))
        takePhoto()
        camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
        takePhoto()
        val (confirmed, previewing) = camera.source.photos
        // CameraActivity returns the captures only on FinishCapturing, and the test activity sets no result.
        var event: SingleEvent? = null
        val collector = CoroutineScope(Dispatchers.Main.immediate).launch { event = camera.viewModel.uiEvent.first() }
        try {
            camera.compose.activity.onBackPressedDispatcher.onBackPressed()
            camera.waitUntil("Back did not delete the photo in preview.") { !previewing.exists() }
            camera.tap(camera.string(R.string.ly_img_camera_button_close))
            camera.tapText(camera.string(R.string.ly_img_camera_dialog_delete_recordings_button_confirm))

            camera.waitUntil("Leaving the session did not delete the confirmed photo.") { !confirmed.exists() }
        } finally {
            collector.cancel()
        }
        assertTrue("The camera did not close.", camera.compose.activity.isFinishing)
        assertNull("Leaving the session returned the captures.", event)
        assertTrue("The session still holds captures.", camera.viewModel.recordingManager.state.captures.isEmpty())
    }

    // @requirement(photo-capturing/photo-result-contract/failed-shot-keeps-session-usable)
    // @mutation(CameraViewModel.kt::capturePhoto: the failure path does not finish the shot)
    @Test
    fun aFailedShotKeepsTheCapturesAndTheShutterReady() {
        camera.start(CameraConfiguration(captureType = CaptureType.Photo))
        takePhoto()
        camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
        val first = camera.source.photos.single()

        camera.source.failNextPhoto = true
        takePhoto()

        assertNull("A failed shot opened the preview.", camera.viewModel.previewingPhotoUri)
        assertEquals(
            "A failed shot changed the captures.",
            listOf(Uri.fromFile(first)),
            camera.viewModel.recordingManager.state.captures.map { (it as Capture.Photo).uri },
        )
        camera.compose.onNodeWithContentDescription(camera.string(R.string.ly_img_camera_button_shutter)).assertIsEnabled()

        takePhoto()
        assertTrue("The retry did not open the preview.", camera.viewModel.previewingPhotoUri != null)
        camera.tapText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
        val captures = (camera.finishSession() as CameraResult.Captures).captures
        assertEquals(
            "The result does not hold the two real photos.",
            camera.source.photos.map(Uri::fromFile),
            captures.map { (it as Capture.Photo).uri },
        )
        assertEquals(2, camera.source.photos.size)
    }

    /**
     * Taps the shutter and waits until the shot ends and the camera is idle again.
     */
    private fun takePhoto() {
        val shots = camera.source.shots
        camera.tapShutter()
        camera.waitUntil("The shutter fired no shot.") {
            camera.source.shots == shots + 1 &&
                camera.viewModel.recordingManager.state.status is RecordingManager.Status.Idle
        }
        camera.compose.waitForIdle()
    }

    private fun assertNoPreview() {
        assertNull("The shot opened the preview.", camera.viewModel.previewingPhotoUri)
        assertFalse(
            "The preview actions are shown.",
            camera.compose.onAllNodesWithText(camera.string(R.string.ly_img_camera_button_photo_preview_done))
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }
}
