package ly.img.camera

import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.ZoomState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.lifecycle.MutableLiveData
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.util.concurrent.Futures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy

/**
 * The pinch on the camera preview. CameraX binds no camera on the JVM, so the test gives the camera a [TestCamera] that
 * reports a zoom range of 1x to 4x and takes each zoom ratio the camera sets, as CameraX does.
 */
@RunWith(AndroidJUnit4::class)
class CameraZoomTest {
    @get:Rule
    internal val camera = CameraScreenRule()

    // @requirement(camera-zoom/zoom-camera/pinch-zoom)
    @Test
    fun aPinchZoomsInAndOutWithinTheCamerasRange() {
        camera.start()
        val lens = TestCamera(minZoom = 1f, maxZoom = 4f)
        camera.viewModel.cameraState.camera = lens.camera

        // The zoom detector drops the motion inside the touch slop, so each pinch spans hundreds of pixels.
        pinch(from = 200f, to = 600f)
        val zoomedIn = lens.zoomRatio
        assertTrue("A pinch out did not zoom in: $zoomedIn", zoomedIn > 1.5f && zoomedIn < 4f)
        pinch(from = 50f, to = 1000f)
        assertEquals("A wide pinch out zoomed past the maximum.", 4f, lens.zoomRatio, 0.001f)

        pinch(from = 600f, to = 200f)
        val zoomedOut = lens.zoomRatio
        assertTrue("A pinch in did not zoom out: $zoomedOut", zoomedOut > 1f && zoomedOut < 3f)
        pinch(from = 1000f, to = 50f)
        assertEquals("A wide pinch in zoomed past the minimum.", 1f, lens.zoomRatio, 0.001f)
    }

    /**
     * Pinches two fingers on the preview from [from] to [to] pixels apart, on a horizontal line through its center.
     */
    private fun pinch(
        from: Float,
        to: Float,
    ) {
        camera.compose.onNodeWithTag(CAMERA_PREVIEW_TEST_TAG).performTouchInput {
            pinch(
                start0 = center - Offset(from / 2, 0f),
                end0 = center - Offset(to / 2, 0f),
                start1 = center + Offset(from / 2, 0f),
                end1 = center + Offset(to / 2, 0f),
            )
        }
        camera.compose.waitForIdle()
    }

    /**
     * A CameraX [Camera] with only a zoom state and a zoom control. Every other call returns null.
     */
    private class TestCamera(
        private val minZoom: Float,
        private val maxZoom: Float,
    ) {
        private val zoomState = MutableLiveData<ZoomState>(state(1f))

        val zoomRatio: Float
            get() = checkNotNull(zoomState.value).zoomRatio

        private val info = proxy<CameraInfo> { name, _ -> if (name == "getZoomState") zoomState else null }

        private val control = proxy<CameraControl> { name, args ->
            if (name == "setZoomRatio") zoomState.value = state(args[0] as Float)
            Futures.immediateFuture(null)
        }

        val camera = proxy<Camera> { name, _ ->
            when (name) {
                "getCameraInfo" -> info
                "getCameraControl" -> control
                else -> null
            }
        }

        private fun state(ratio: Float) = object : ZoomState {
            override fun getZoomRatio() = ratio

            override fun getMaxZoomRatio() = maxZoom

            override fun getMinZoomRatio() = minZoom

            override fun getLinearZoom() = (ratio - minZoom) / (maxZoom - minZoom)
        }

        private inline fun <reified T> proxy(crossinline answer: (String, Array<Any?>) -> Any?): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
                answer(method.name, args ?: emptyArray())
            } as T
    }
}
