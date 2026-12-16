package ly.img.editor.core.ui.library.components.grid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import ly.img.editor.core.LocalEditorScope
import ly.img.editor.core.library.data.RegisteredImageGetContent
import ly.img.editor.core.library.data.registeredImageMimeTypes

/** The file picker contract of an upload button: image pickers offer the formats the engine decodes. */
@Composable
internal fun rememberUploadGetContent(): RegisteredImageGetContent {
    val engine = LocalEditorScope.current.run { editorContext.engine }
    return remember(engine) { RegisteredImageGetContent(engine.editor.registeredImageMimeTypes()) }
}
