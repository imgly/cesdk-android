package ly.img.camera

import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.util.concurrent.Futures
import ly.img.camera.core.Capture
import ly.img.camera.core.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy
import kotlin.time.Duration.Companion.seconds

/**
 * The lens and the flash of a video session, with a stand-in capture source in place of the device camera. CameraX
 * binds no camera on the JVM, so the tests read the lens that the camera state selects and the torch commands that a
 * [TorchCamera] receives.
 */
@RunWith(AndroidJUnit4::class)
class CameraLensAndFlashTest {
    @get:Rule
    internal val camera = CameraScreenRule()

    // @requirement(video-recording/camera-controls/opens-on-back-camera)
    @Test
    fun aVideoSessionOpensOnTheBackCamera() {
        camera.start()

        assertFalse("A video session opened on the front camera.", camera.viewModel.cameraState.showFrontCamera)
    }

    /**
     * Video editor camera. The light itself needs a device; the test proves that the camera sends the torch command
     * and does not turn the torch off while the clip records.
     */
    // @requirement(video-recording/camera-controls/flash-lights-recording)
    @Test
    fun theFlashLightsTheWholeRecordingAndTheFrontCameraHasNoFlash() {
        camera.start()
        val lens = TorchCamera()
        camera.viewModel.cameraState.camera = lens.camera

        camera.tap(camera.string(R.string.ly_img_camera_button_toggle_flash))
        assertEquals("The flash did not turn the torch on.", listOf(true), lens.torchCommands)

        camera.tapShutter()
        assertTrue("The shutter started no clip.", camera.source.isRecording)
        camera.source.record(2.seconds)
        camera.compose.waitForIdle()
        assertEquals("The torch changed while the clip recorded.", listOf(true), lens.torchCommands)
        camera.tapShutter()
        camera.waitUntil("The clip did not reach the session.") {
            camera.viewModel.recordingManager.state.captures.size == 1
        }
        assertEquals("The torch turned off before the clip stopped.", listOf(true), lens.torchCommands)

        camera.tap(camera.string(R.string.ly_img_camera_button_flip_camera))
        assertTrue("The flip did not select the front camera.", camera.viewModel.cameraState.showFrontCamera)
        assertTrue(
            "The front camera offers a flash control.",
            camera.compose.onAllNodesWithContentDescription(camera.string(R.string.ly_img_camera_button_toggle_flash))
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    /**
     * Video editor camera.
     */
    // @requirement(video-recording/camera-controls/front-back-switch)
    @Test
    fun theFlipDuringARecordingSwitchesTheCameraAndKeepsTheClip() {
        camera.start()
        val cameraState = camera.viewModel.cameraState
        assertFalse("The session did not start on the back camera.", cameraState.showFrontCamera)

        camera.tapShutter()
        camera.source.record(1.seconds)
        camera.compose.waitForIdle()
        camera.tap(camera.string(R.string.ly_img_camera_button_flip_camera))

        assertTrue("The flip did not select the front camera.", cameraState.showFrontCamera)
        assertTrue("The flip stopped the recording.", camera.source.isRecording)
        assertEquals("The flip started a second clip.", 1, camera.source.startedClips)

        camera.source.record(2.seconds)
        camera.compose.waitForIdle()
        camera.tapShutter()
        camera.waitUntil("The clip did not reach the session.") {
            camera.viewModel.recordingManager.state.captures.size == 1
        }

        val recording = (camera.viewModel.recordingManager.state.captures.single() as Capture.Video).recording
        assertEquals("The clip across the flip is not one clip.", 1, camera.source.files.size)
        assertEquals("The clip lost the footage after the flip.", 2.seconds, recording.duration)
    }

    /**
     * A CameraX [Camera] with only a camera control that keeps each torch command. Every other call returns null.
     */
    private class TorchCamera {
        val torchCommands = mutableListOf<Boolean>()

        private val control = proxy<CameraControl> { name, args ->
            if (name == "enableTorch") torchCommands += args[0] as Boolean
            Futures.immediateFuture(null)
        }

        val camera = proxy<Camera> { name, _ -> if (name == "getCameraControl") control else null }

        private inline fun <reified T> proxy(crossinline answer: (String, Array<Any?>) -> Any?): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
                answer(method.name, args ?: emptyArray())
            } as T
    }
}
