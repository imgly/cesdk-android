package ly.img.camera

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.img.camera.core.R
import ly.img.camera.record.RecordingManager
import ly.img.camera.record.Timer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.seconds

/**
 * The camera's timer, with a stand-in capture source in place of the device camera. A tap on the shutter shows the
 * countdown, and the clip starts only when the countdown ends. The test moves the main looper's clock, so a second of
 * the countdown takes no real time.
 */
@RunWith(AndroidJUnit4::class)
class TimerCountdownTest {
    @get:Rule
    internal val camera = CameraScreenRule()

    // @requirement(timers/countdown-before-capture/timer-options)
    @Test
    fun theTimerMenuOffersOffThreeAndTenSecondsWithOffAsTheDefault() {
        camera.start()
        assertEquals("The timer is not off by default.", Timer.Off, camera.viewModel.recordingManager.state.timer)

        camera.tap(camera.string(R.string.ly_img_camera_button_timer))

        listOf(
            R.string.ly_img_camera_timer_option_off,
            R.string.ly_img_camera_timer_option_3,
            R.string.ly_img_camera_timer_option_10,
        ).forEach { option ->
            camera.compose.onNodeWithText(camera.string(option)).assertIsDisplayed()
        }
    }

    // @requirement(timers/countdown-before-capture/countdown-then-capture)
    @Test
    fun theClipStartsWhenTheCountdownEnds() {
        camera.start()
        selectTimer(R.string.ly_img_camera_timer_option_3)

        camera.tapShutter()

        listOf("3", "2", "1").forEach { second ->
            camera.compose.onNodeWithText(second).assertIsDisplayed()
            assertEquals("The clip started before the countdown ended.", 0, camera.source.startedClips)
            camera.advanceBy(1.seconds)
        }
        camera.waitUntil("The clip did not start when the countdown ended.") { camera.source.isRecording }
        assertEquals(1, camera.source.startedClips)
    }

    // @requirement(timers/countdown-before-capture/timer-off-captures-immediately)
    @Test
    fun withTheTimerOffTheClipStartsAtOnce() {
        camera.start()

        camera.tapShutter()

        assertTrue("The clip did not start at the tap.", camera.source.isRecording)
        assertTrue(
            "The camera shows a countdown with the timer off.",
            camera.viewModel.recordingManager.state.status !is RecordingManager.Status.TimerRunning,
        )
    }

    // @requirement(timers/countdown-before-capture/countdown-cancelable)
    @Test
    fun aSecondTapCancelsTheCountdown() {
        camera.start()
        selectTimer(R.string.ly_img_camera_timer_option_3)
        camera.tapShutter()
        camera.advanceBy(1.seconds)

        camera.tapShutter()
        camera.advanceBy(5.seconds)

        assertEquals("A cancelled countdown started a clip.", 0, camera.source.startedClips)
        assertEquals(RecordingManager.Status.Idle, camera.viewModel.recordingManager.state.status)
    }

    // @requirement(timers/countdown-before-capture/countdown-stopped-by-backgrounding)
    @Test
    fun goingToTheBackgroundStopsTheCountdown() {
        camera.start()
        selectTimer(R.string.ly_img_camera_timer_option_3)
        camera.tapShutter()
        camera.advanceBy(1.seconds)

        camera.compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        camera.advanceBy(5.seconds)
        camera.compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        camera.advanceBy(5.seconds)

        assertEquals("The countdown went on in the background and started a clip.", 0, camera.source.startedClips)
        assertEquals(RecordingManager.Status.Idle, camera.viewModel.recordingManager.state.status)
    }

    private fun selectTimer(option: Int) {
        camera.tap(camera.string(R.string.ly_img_camera_button_timer))
        camera.tapText(camera.string(option))
    }
}
