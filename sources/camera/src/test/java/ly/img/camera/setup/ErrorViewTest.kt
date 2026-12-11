package ly.img.camera.setup

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ly.img.camera.core.R
import ly.img.engine.EngineException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * The error screen of the camera shows the headline that a CE.SDK error's code resolves to, not the engine's raw
 * message, and the camera's own wording for any other error.
 */
@RunWith(AndroidJUnit4::class)
class ErrorViewTest {
    @get:Rule
    val compose = createComposeRule()

    // @requirement(error-messaging/editor-shows-resolved-error-copy/mobile-surfaces-show-resolved-copy)
    @Test
    fun aCameraEngineErrorShowsTheShippedHeadline() {
        val error = EngineException(message = RAW_MESSAGE, code = "EDITOR.NO_SCENE_AVAILABLE")
        compose.setContent { Column { ErrorView(error = error, onClose = {}) } }

        compose.onNode(hasText(NO_SCENE_HEADLINE)).assertIsDisplayed()
        compose.onNode(hasText(RAW_MESSAGE, substring = true)).assertDoesNotExist()
    }

    @Test
    fun aPlainErrorShowsTheCameraWording() {
        compose.setContent { Column { ErrorView(error = IOException(RAW_MESSAGE), onClose = {}) } }

        val title = ApplicationProvider.getApplicationContext<android.content.Context>()
            .getString(R.string.ly_img_camera_error_title)
        compose.onNode(hasText(title)).assertIsDisplayed()
        compose.onNode(hasText(RAW_MESSAGE, substring = true)).assertDoesNotExist()
    }

    private companion object {
        const val RAW_MESSAGE = "No scene is loaded."

        /** The English copy of EDITOR.NO_SCENE_AVAILABLE in scripts/localization/mobile-errors.tsv. */
        const val NO_SCENE_HEADLINE = "There's no design open yet. Create or open one to continue."
    }
}
