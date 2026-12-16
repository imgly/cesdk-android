package ly.img.editor.core.library.data

import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import ly.img.engine.EditorApi
import ly.img.engine.UnstableEngineApi

/** The image MIME types the editor handles without a registered codec. */
private val builtInImageMimeTypes = listOf(
    "image/jpeg",
    "image/png",
    "image/webp",
    "image/gif",
    "image/bmp",
    "image/heic",
    "image/heif",
    "image/svg+xml",
)

/**
 * The MIME types an image upload picker offers: what the engine decodes itself plus the MIME types of the
 * registered codecs. A format whose decode trait is not enabled has no codec, so it is not in the list.
 */
internal fun imagePickerMimeTypes(registeredMimeTypes: List<String>): List<String> =
    (builtInImageMimeTypes + registeredMimeTypes).distinct()

/**
 * [ActivityResultContracts.GetContent] that offers the formats the engine can decode instead of every image file.
 * Other filters, such as video, pass through unchanged.
 *
 * @param registeredImageMimeTypes the MIME types of the registered image codecs, see [registeredImageMimeTypes].
 */
class RegisteredImageGetContent(
    private val registeredImageMimeTypes: List<String>,
) : ActivityResultContracts.GetContent() {
    override fun createIntent(
        context: Context,
        input: String,
    ): Intent = if (input == "image/*") {
        super.createIntent(context, "*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, imagePickerMimeTypes(registeredImageMimeTypes).toTypedArray())
    } else {
        super.createIntent(context, input)
    }
}

/** The MIME types of the registered image codecs, read now: codecs can be registered at any time. */
@OptIn(UnstableEngineApi::class)
fun EditorApi.registeredImageMimeTypes(): List<String> = getRegisteredImageCodecs().flatMap { it.mimeTypes }
