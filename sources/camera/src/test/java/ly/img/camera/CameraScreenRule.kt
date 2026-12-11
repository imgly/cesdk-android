package ly.img.camera

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.camera.core.Preview
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import ly.img.camera.components.CameraView
import ly.img.camera.core.CameraConfiguration
import ly.img.camera.core.CameraMode
import ly.img.camera.core.CameraResult
import ly.img.camera.core.CaptureMedia
import ly.img.camera.core.EngineConfiguration
import ly.img.camera.core.R
import ly.img.camera.preview.pinchToZoom
import ly.img.camera.record.RecordingManager
import ly.img.camera.util.SingleEvent
import ly.img.editor.core.theme.EditorTheme
import ly.img.engine.Engine
import org.junit.Assert.assertEquals
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Shadows.shadowOf
import kotlin.time.Duration
import kotlin.time.toJavaDuration

/**
 * The tag of the stand-in preview in [CameraScreenRule].
 */
internal const val CAMERA_PREVIEW_TEST_TAG = "camera-preview"

/**
 * Shows the camera screen as [CameraActivity] does, with a [StandInCaptureSource] in place of the device camera and
 * the engine on the JVM. The preview is an empty box with the pinch to zoom of the camera preview, so the screen shows
 * no camera picture. The rule stops the engine after the test.
 *
 * Under Robolectric the test runs on the main thread, and a task that is posted to the main looper runs only when the
 * test runs the looper. The engine and the camera's countdown post to it, so the functions here run it.
 */
internal class CameraScreenRule : TestRule {
    val compose = createAndroidComposeRule<ComponentActivity>()

    lateinit var viewModel: CameraViewModel
        private set

    private var pumpMainLooper by mutableStateOf(false)

    lateinit var source: StandInCaptureSource
        private set

    override fun apply(
        base: Statement,
        description: Description,
    ): Statement = compose.apply(
        object : Statement() {
            override fun evaluate() {
                try {
                    base.evaluate()
                } finally {
                    if (::viewModel.isInitialized) {
                        // No ViewModelStore owns the view model, so its scope ends here, as it does when the activity ends.
                        viewModel.viewModelScope.cancel()
                        viewModel.engine.stop()
                    }
                }
            }
        },
        description,
    )

    /**
     * Starts the engine, loads the camera's scene and shows the screen, as [CameraActivity] does once the camera
     * permission is granted. With [awaitReady], it waits until the shutter can record, which a reaction reaches only
     * after its video loads.
     */
    fun start(
        configuration: CameraConfiguration = CameraConfiguration(),
        mode: CameraMode = CameraMode.Standard(),
        awaitReady: Boolean = true,
    ) {
        val application = compose.activity.application
        Engine.init(application)
        source = StandInCaptureSource(application.filesDir)
        val input = CaptureMedia.Input(EngineConfiguration(license = LICENSE), configuration, mode)
        viewModel = CameraViewModel(
            application,
            SavedStateHandle(mapOf(CaptureMedia.INTENT_KEY_CAMERA_INPUT to input)),
            source,
        )
        runOnMainThread {
            viewModel.engine.start(license = LICENSE, userId = USER_ID)
            viewModel.loadScene()
        }
        // CameraX binds no camera on the JVM, so the flip needs a preview to hand the engine.
        viewModel.cameraState.previewUseCase = Preview.Builder().build()
        // CameraActivity has no action bar. The test activity's bar would cover the toolbar and the timecode.
        compose.activity.actionBar?.hide()
        compose.setContent {
            // Only during a capture, otherwise the pump runs the countdown's steps without the test.
            // `delay`, not `withFrameNanos`: a frame request keeps Compose busy, so `waitForIdle` never returns.
            if (pumpMainLooper) {
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(FRAME_MILLIS)
                        drainMainLooper()
                    }
                }
            }
            EditorTheme(useDarkTheme = true) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CameraView(
                        modifier = Modifier.fillMaxSize(),
                        viewModel = viewModel,
                        orientation = 0,
                        rotation = { 0f },
                    ) { modifier ->
                        Box(modifier = modifier.pinchToZoom(viewModel.cameraState).testTag(CAMERA_PREVIEW_TEST_TAG))
                        LaunchedEffect(Unit) { viewModel.cameraState.isReady = true }
                    }
                }
            }
        }
        if (awaitReady) {
            waitUntil("The camera is not ready to record.") {
                viewModel.recordingManager.state.status !is RecordingManager.Status.Disabled
            }
        }
        compose.waitForIdle()
    }

    /**
     * Waits for the next event that the camera sends to [CameraActivity], such as the end of the session.
     */
    fun nextEvent(): SingleEvent = nextEvent("The camera sent no event.")

    /**
     * Waits for the next event as [nextEvent] does, and fails with [message] when none arrives.
     */
    fun nextEvent(message: String): SingleEvent {
        var event: SingleEvent? = null
        val collector = CoroutineScope(Dispatchers.Main.immediate).launch { event = viewModel.uiEvent.first() }
        try {
            waitUntil(message) { event != null }
        } finally {
            collector.cancel()
        }
        return checkNotNull(event)
    }

    /**
     * Taps Continue, and returns the result that [CameraActivity] gives the app when the session ends.
     */
    fun finishSession(): CameraResult {
        tap(string(R.string.ly_img_camera_button_continue))
        assertEquals("Continue did not end the session.", SingleEvent.FinishCapturing, nextEvent())
        return viewModel.getResult()
    }

    /**
     * Taps the shutter. A tap starts or stops a clip, or starts or cancels the countdown when a timer is set.
     */
    fun tapShutter() {
        compose.onNodeWithContentDescription(string(R.string.ly_img_camera_button_shutter)).performTouchInput { click() }
        compose.waitForIdle()
    }

    fun tap(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        compose.waitForIdle()
    }

    fun tapText(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    fun string(id: Int): String = compose.activity.getString(id)

    /**
     * Moves the main looper's clock on by [duration] and runs the tasks that are due, such as the steps of the
     * countdown.
     */
    fun advanceBy(duration: Duration) {
        shadowOf(Looper.getMainLooper()).idleFor(duration.toJavaDuration())
        compose.waitForIdle()
    }

    /**
     * Records a clip of [duration] with the shutter, and waits until it is a capture of the session.
     */
    fun recordClip(duration: Duration) {
        val captures = viewModel.recordingManager.state.captures.size
        tapShutter()
        check(source.isRecording) { "The shutter started no clip." }
        source.record(duration)
        compose.waitForIdle()
        tapShutter()
        waitUntil("The clip did not reach the session.") { viewModel.recordingManager.state.captures.size == captures + 1 }
    }

    /**
     * Runs the main looper until [condition] holds, and fails with [message] after [timeoutNanos], 10 s by default.
     */
    fun waitUntil(
        message: String,
        timeoutNanos: Long = TIMEOUT_NANOS,
        condition: () -> Boolean,
    ) {
        val deadline = System.nanoTime() + timeoutNanos
        while (!condition()) {
            check(System.nanoTime() < deadline) { message }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
    }

    /**
     * Runs [block] on the main thread and returns its result. `runBlocking` cannot wait for the engine, because the
     * engine answers through the main looper, which a blocked main thread never runs.
     */
    fun <T> runOnMainThread(block: suspend CoroutineScope.() -> T): T {
        val result = CoroutineScope(Dispatchers.Main.immediate).async(start = CoroutineStart.UNDISPATCHED, block = block)
        try {
            // The first engine start of a JVM loads the host library, which takes longer on a busy CI runner.
            waitUntil("The engine call did not return within 60 s.", ENGINE_TIMEOUT_NANOS) { result.isCompleted }
        } catch (error: IllegalStateException) {
            // Cancelled, otherwise a late callback resumes the block during a later test of this JVM.
            result.cancel()
            throw error
        }
        return runBlocking { result.await() }
    }

    /**
     * The image of [node]. Compose's `captureToImage` waits for a drawn frame but does not run the main looper, so the
     * composition runs the due main looper tasks once per frame until the capture ends. The test class needs
     * `@GraphicsMode(NATIVE)` and [ShadowFrameCommitViewTreeObserver], otherwise no frame commits and the capture
     * times out.
     */
    fun captureToImage(node: SemanticsNodeInteraction): ImageBitmap {
        pumpMainLooper = true
        try {
            return node.captureToImage()
        } finally {
            pumpMainLooper = false
            compose.waitForIdle()
        }
    }

    /**
     * Runs the main looper tasks that are due, until none is due or 1 s passes. Robolectric's `idle()` has no time
     * limit, and it never returns while the engine posts its next frame from each frame.
     */
    private fun drainMainLooper() {
        val looper = shadowOf(Looper.getMainLooper())
        val end = System.nanoTime() + DRAIN_BUDGET_NANOS
        while (!looper.isIdle && System.nanoTime() < end) {
            looper.runOneTask()
        }
    }

    private companion object {
        val LICENSE: String = checkNotNull(System.getenv("UBQ_HOST_TEST_LICENSE")) {
            "UBQ_HOST_TEST_LICENSE is not set: run the tests through Gradle (bindings/android/engine/host.gradle)."
        }
        const val USER_ID = "camera-test"
        const val TIMEOUT_NANOS = 10_000_000_000L
        const val ENGINE_TIMEOUT_NANOS = 60_000_000_000L
        const val DRAIN_BUDGET_NANOS = 1_000_000_000L
        const val FRAME_MILLIS = 16L
    }
}
