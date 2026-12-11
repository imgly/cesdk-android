package ly.img.camera

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.img.camera.core.CameraConfiguration
import ly.img.camera.core.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.seconds

/**
 * The shutter's segment ring and the recording indicators, read as pixels. Robolectric draws with the native graphics
 * of the host, so the colors are the ones that the camera draws. The recording color is pure green, so a pixel in it
 * differs from the default red and from the white ring.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(shadows = [ShadowFrameCommitViewTreeObserver::class])
class RecordingIndicatorTest {
    @get:Rule
    internal val camera = CameraScreenRule()

    // @requirement(record-multiple-clips/multi-take-session/segments-visualized)
    @Test
    fun theRingShowsEachTakeAgainstTheTargetDuration() {
        camera.start(CameraConfiguration(recordingColor = GREEN, maxTotalDuration = 10.seconds))

        camera.recordClip(2.seconds)
        camera.recordClip(3.seconds)
        val ring = shutterImage()

        // Of the 10 s target, the takes fill 0 to 20 % and 21 to 50 % of the ring, and the rest stays free.
        assertTrue("The first take is not on the ring.", isGreen(ring.atRing(0.10)))
        assertTrue("The second take is not on the ring.", isGreen(ring.atRing(0.40)))
        assertTrue("The ring shows no gap between the takes.", !isGreen(ring.atRing(0.206)))
        assertTrue("The free part of the target shows as recorded.", !isGreen(ring.atRing(0.60)))
        assertTrue("The free part of the target shows as recorded.", !isGreen(ring.atRing(0.90)))
    }

    // @requirement(video-recording/recording-configuration/recording-color-applied)
    // @mutation(RecordingButton.kt::RecordingButton: the recording fill uses the background color)
    @Test
    fun theShutterAndTheTimecodeUseTheRecordingColorWhileRecording() {
        camera.start(CameraConfiguration(recordingColor = GREEN, maxTotalDuration = 10.seconds))

        camera.tapShutter()
        // The timecode shows the status before the last one, so 1.5 s shows as 0:01.
        camera.source.record(1.5.seconds)
        camera.compose.waitForIdle()
        val shutter = shutterImage()
        val timecode = camera.compose.onNodeWithText("0:01").fetchSemanticsNode().boundsInRoot
        val root = camera.captureToImage(camera.compose.onRoot()).toPixelMap()

        val center = shutter.width / 2
        assertTrue("The shutter does not fill with the recording color.", isGreen(shutter[center, center + shutter.width / 4]))
        assertTrue("The take in progress is not in the recording color.", isGreen(shutter.atRing(0.05)))
        val density = camera.compose.activity.resources.displayMetrics.density
        val dot = Offset(timecode.left - 13 * density, timecode.center.y)
        assertTrue("The timecode's dot is not in the recording color.", isGreen(root[dot.x.toInt(), dot.y.toInt()]))
        camera.tapShutter()
    }

    private fun shutterImage() = camera
        .captureToImage(camera.compose.onNodeWithContentDescription(camera.string(R.string.ly_img_camera_button_shutter)))
        .toPixelMap()

    /**
     * The pixel at [fraction] of the way round the segment ring, clockwise from the top. The ring runs 2.5 dp inside the
     * shutter's edge.
     */
    private fun PixelMap.atRing(fraction: Double): Color {
        val center = width / 2.0
        val radius = center - RING_INSET_DP * camera.compose.activity.resources.displayMetrics.density
        val angle = -PI / 2 + fraction * 2 * PI
        return this[(center + radius * cos(angle)).toInt(), (center + radius * sin(angle)).toInt()]
    }

    private fun isGreen(color: Color) = color.green > 0.6f && color.red < 0.3f && color.blue < 0.3f

    private companion object {
        val GREEN = Color(0xFF00FF00)

        const val RING_INSET_DP = 2.5
    }
}
