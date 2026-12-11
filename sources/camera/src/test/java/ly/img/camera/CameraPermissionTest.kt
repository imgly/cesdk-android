package ly.img.camera

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.img.camera.core.CameraConfiguration
import ly.img.camera.core.CaptureMedia
import ly.img.camera.core.CaptureType
import ly.img.camera.core.EngineConfiguration
import ly.img.editor.core.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import ly.img.camera.core.R as CameraR

/**
 * The permission screen of [CameraActivity] on the JVM, where the app has no permission until the test grants one. The
 * camera never opens here, so the test proves which permissions the camera asks for, not the system dialog.
 */
@RunWith(AndroidJUnit4::class)
class CameraPermissionTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    /**
     * Video camera. Each permission button asks for one permission, so the test denies the camera and the microphone
     * one after the other.
     */
    // @requirement(video-recording/record-video/recording-permissions)
    @Test
    fun aVideoSessionAsksForTheCameraAndTheMicrophoneAndRecordsNothingWhenDenied() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val input = CaptureMedia.Input(
            EngineConfiguration(
                license = checkNotNull(System.getenv("UBQ_HOST_TEST_LICENSE")) {
                    "UBQ_HOST_TEST_LICENSE is not set: run the tests through Gradle (bindings/android/engine/host.gradle)."
                },
            ),
            CameraConfiguration(captureType = CaptureType.Video),
        )
        val title = context.getString(R.string.ly_img_editor_permission_view_title_camera_and_microphone)
        ActivityScenario.launch<CameraActivity>(CaptureMedia().createIntent(context, input)).use { scenario ->
            compose.waitForIdle()
            compose.onNodeWithText(title).assertIsDisplayed()

            listOf(
                R.string.ly_img_editor_permission_view_button_camera to Manifest.permission.CAMERA,
                R.string.ly_img_editor_permission_view_button_microphone to Manifest.permission.RECORD_AUDIO,
            ).forEach { (button, permission) ->
                // With a rationale to show, a denial opens no settings dialog over the buttons.
                scenario.onActivity { shadowOf(it.packageManager).setShouldShowRequestPermissionRationale(permission, true) }
                compose.onNodeWithText(context.getString(button)).performClick()
                compose.waitForIdle()
                scenario.onActivity { activity ->
                    val request = checkNotNull(shadowOf(activity).lastRequestedPermission) {
                        "The camera asked for no permission."
                    }
                    assertEquals(
                        "The button did not ask for $permission.",
                        listOf(permission),
                        request.requestedPermissions.toList(),
                    )
                    activity.onRequestPermissionsResult(
                        request.requestCode,
                        request.requestedPermissions,
                        intArrayOf(PackageManager.PERMISSION_DENIED),
                    )
                }
                compose.waitForIdle()
            }

            compose.onNodeWithText(title).assertIsDisplayed()
            assertTrue(
                "The camera shows a shutter without the permissions.",
                compose.onAllNodesWithContentDescription(context.getString(CameraR.string.ly_img_camera_button_shutter))
                    .fetchSemanticsNodes().isEmpty(),
            )
        }
    }

    /**
     * Video camera. With the camera granted and the microphone denied, the session keeps the permission view, so it
     * never records video without audio.
     */
    // @requirement(video-recording/record-video/recording-permissions)
    @Test
    fun aVideoSessionWithTheCameraButNoMicrophoneKeepsThePermissionView() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        val input = CaptureMedia.Input(
            EngineConfiguration(
                license = checkNotNull(System.getenv("UBQ_HOST_TEST_LICENSE")) {
                    "UBQ_HOST_TEST_LICENSE is not set: run the tests through Gradle (bindings/android/engine/host.gradle)."
                },
            ),
            CameraConfiguration(captureType = CaptureType.Video),
        )
        val title = context.getString(R.string.ly_img_editor_permission_view_title_camera_and_microphone)
        ActivityScenario.launch<CameraActivity>(CaptureMedia().createIntent(context, input)).use { scenario ->
            compose.waitForIdle()
            compose.onNodeWithText(title).assertIsDisplayed()

            scenario.onActivity {
                shadowOf(it.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO, true)
            }
            compose.onNodeWithText(context.getString(R.string.ly_img_editor_permission_view_button_microphone)).performClick()
            compose.waitForIdle()
            scenario.onActivity { activity ->
                val request = checkNotNull(shadowOf(activity).lastRequestedPermission) { "The camera asked for no permission." }
                assertEquals(listOf(Manifest.permission.RECORD_AUDIO), request.requestedPermissions.toList())
                activity.onRequestPermissionsResult(
                    request.requestCode,
                    request.requestedPermissions,
                    intArrayOf(PackageManager.PERMISSION_DENIED),
                )
            }
            compose.waitForIdle()

            compose.onNodeWithText(title).assertIsDisplayed()
        }
    }

    // @requirement(photo-capturing/capture-photo/photo-mode-skips-microphone)
    // @mutation(CameraActivity.kt::onCreate: the microphone is always required)
    @Test
    fun aPhotoSessionAsksOnlyForTheCameraAndShowsTheDeniedState() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val input = CaptureMedia.Input(
            EngineConfiguration(
                license = checkNotNull(System.getenv("UBQ_HOST_TEST_LICENSE")) {
                    "UBQ_HOST_TEST_LICENSE is not set: run the tests through Gradle (bindings/android/engine/host.gradle)."
                },
            ),
            CameraConfiguration(captureType = CaptureType.Photo),
        )
        ActivityScenario.launch<CameraActivity>(CaptureMedia().createIntent(context, input)).use { scenario ->
            compose.waitForIdle()
            compose.onNodeWithText(context.getString(R.string.ly_img_editor_permission_view_title_camera)).assertIsDisplayed()
            assertTrue(
                "A photo session offers the microphone permission.",
                compose.onAllNodesWithText(context.getString(R.string.ly_img_editor_permission_view_button_microphone))
                    .fetchSemanticsNodes().isEmpty(),
            )

            compose.onNodeWithText(context.getString(R.string.ly_img_editor_permission_view_button_camera)).performClick()
            compose.waitForIdle()
            scenario.onActivity { activity ->
                val request = checkNotNull(shadowOf(activity).lastRequestedPermission) { "The camera asked for no permission." }
                assertEquals(
                    "A photo session asked for more than the camera.",
                    listOf(Manifest.permission.CAMERA),
                    request.requestedPermissions.toList(),
                )
                activity.onRequestPermissionsResult(
                    request.requestCode,
                    request.requestedPermissions,
                    intArrayOf(PackageManager.PERMISSION_DENIED),
                )
            }
            compose.waitForIdle()

            compose.onNodeWithText(context.getString(R.string.ly_img_editor_permission_view_title_camera)).assertIsDisplayed()
        }
    }
}
