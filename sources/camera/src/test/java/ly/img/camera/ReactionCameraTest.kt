package ly.img.camera

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.img.camera.core.CameraMode
import ly.img.camera.core.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.time.Duration.Companion.seconds

/**
 * The lens of a reaction session, with a stand-in capture source in place of the device camera. CameraX binds no camera
 * on the JVM, so the test reads the lens that the camera state selects for the bind, not the lens that CameraX opens.
 */
@RunWith(AndroidJUnit4::class)
class ReactionCameraTest {
    @get:Rule
    internal val camera = CameraScreenRule()

    // @requirement(reactions/reaction-session/starts-on-front-camera)
    @Test
    fun aReactionStartsOnTheFrontCameraAndCanFlipDuringTheSession() {
        val video = checkNotNull(System.getenv(StandInCaptureSource.TEST_VIDEO)) {
            "${StandInCaptureSource.TEST_VIDEO} is not set: run the tests through Gradle."
        }
        val baseVideo = Uri.fromFile(File(video))
        camera.start(mode = CameraMode.Reaction(video = baseVideo))
        val cameraState = camera.viewModel.cameraState
        assertTrue("A reaction does not start on the front camera.", cameraState.showFrontCamera)

        camera.recordClip(1.seconds)
        camera.tap(camera.string(R.string.ly_img_camera_button_flip_camera))
        assertFalse("The flip did not select the rear camera.", cameraState.showFrontCamera)

        camera.recordClip(1.seconds)
        camera.tap(camera.string(R.string.ly_img_camera_button_flip_camera))
        assertTrue("The second flip did not select the front camera.", cameraState.showFrontCamera)
    }
}
