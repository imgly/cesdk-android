package ly.img.editor.core.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ly.img.editor.core.R
import ly.img.editor.core.iconpack.IconPack
import ly.img.editor.core.iconpack.Plus
import ly.img.editor.core.ui.library.data.font.TypefaceUpload
import ly.img.editor.core.ui.library.util.LibraryEvent

/**
 * The "Uploaded Fonts" title with a button that picks font files. It appears once the engine and the scene are loaded.
 */
@Composable
fun TypefaceUploadHeader(modifier: Modifier = Modifier) {
    val viewModel = viewModel<LibraryViewModel>()
    val available by produceState(initialValue = false) {
        viewModel.ensureTypefaceUploadSource()
        value = true
    }
    if (!available) return
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.onEvent(LibraryEvent.OnUploadTypefaces(uris))
    }
    Row(
        modifier = modifier.padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.ly_img_editor_sheet_font_section_uploaded),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { launcher.launch(TypefaceUpload.mimeTypes.toTypedArray()) }) {
            Icon(IconPack.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(R.string.ly_img_editor_sheet_font_button_upload),
                modifier = Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
