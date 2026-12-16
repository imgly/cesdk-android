package ly.img.editor

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ly.img.editor.core.ExportFormat
import ly.img.editor.core.R
import ly.img.editor.core.UnstableEditorApi
import ly.img.editor.core.component.data.Insets
import ly.img.editor.core.configuration.EditorConfigurationBuilder
import ly.img.editor.core.event.EditorEvent
import ly.img.editor.core.getDisplayMessage
import ly.img.editor.core.iconpack.CloudAlertOutline
import ly.img.editor.core.iconpack.IconPack
import ly.img.editor.core.iconpack.WifiCancel
import ly.img.editor.core.library.data.SystemGalleryConfiguration
import ly.img.editor.core.ui.utils.formatForClip
import ly.img.engine.DesignBlock
import ly.img.engine.Engine
import ly.img.engine.EngineException
import ly.img.engine.MimeType
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/**
 * Base scope class for all the solutions. Contains helper functions, as well as state objects that render
 * overlay content.
 */
@Stable
open class BasicConfigurationBuilder : EditorConfigurationBuilder() {
    /**
     * Whether the in-app system gallery integration is active.
     */
    var systemGalleryConfiguration: SystemGalleryConfiguration by editorContext.mutableStateOf(
        key = KEY_STATE_SYSTEM_GALLERY_CONFIGURATION,
        initial = SystemGalleryConfiguration.Disabled,
    )

    /**
     * Whether [Loading] composable should be visible in the overlay.
     */
    var showLoading: Boolean by editorContext.mutableStateOf(
        key = KEY_STATE_SHOW_LOADING,
        initial = false,
    )

    /**
     * Whether [CloseConfirmationDialog] composable should be visible in the overlay.
     */
    var showCloseConfirmationDialog: Boolean by editorContext.mutableStateOf(
        key = KEY_STATE_SHOW_CONFIRMATION_DIALOG,
        initial = false,
    )

    /**
     * Latest error of the editor. Depending on the type, [NoInternetDialog] or [ErrorDialog]
     * composable is visible in the overlay.
     */
    var error: Throwable? by editorContext.mutableStateOf(
        key = KEY_STATE_ERROR,
        initial = null,
    )

    /**
     * The minimum video duration that [MinimumVideoDurationDialog] shows in the overlay, or null to hide the dialog.
     * [videoExportDuration] sets it when the page is shorter than [ly.img.editor.core.state.EditorState.minVideoDuration].
     */
    @UnstableEditorApi
    var minimumVideoDurationDialog: Duration? by editorContext.mutableStateOf(
        key = KEY_STATE_MINIMUM_VIDEO_DURATION_DIALOG,
        initial = null,
    )

    /**
     * A helper function that returns how much of [page] a video export should cover, under the duration limits that
     * [EditorEvent.ApplyVideoDurationConstraints] sets.
     * A limit that is not positive is ignored, and so is a maximum below the minimum, as in the timeline.
     *
     * @param page the page that should be exported.
     * @return the page duration in seconds, at most the maximum duration. Null when the page is shorter than the
     * minimum duration: then the export must not start, and [minimumVideoDurationDialog] is set to show the limit.
     */
    @UnstableEditorApi
    fun videoExportDuration(page: DesignBlock = requireNotNull(editorContext.engine.scene.getCurrentPage())): Double? {
        val state = editorContext.state.value
        val minDuration = state.minVideoDuration?.takeIf { it > Duration.ZERO }
        val maxDuration = state.maxVideoDuration
            ?.takeIf { it > Duration.ZERO }
            ?.takeIf { minDuration == null || it >= minDuration }
        val pageDuration = editorContext.engine.block.getDuration(page).seconds
        if (minDuration != null && pageDuration < minDuration) {
            minimumVideoDurationDialog = minDuration
            return null
        }
        return (maxDuration?.coerceAtMost(pageDuration) ?: pageDuration).toDouble(DurationUnit.SECONDS)
    }

    /**
     * A helper function that returns the currently active scene or creates it from the given [sceneUri].
     *
     * @param sceneUri the uri to the scene string that should be used to load if scene is not available
     * @return a scene design block.
     */
    suspend fun getOrLoadScene(
        `_`: Nothing = nothing,
        sceneUri: Uri,
    ): DesignBlock = editorContext.engine.scene.get() ?: editorContext.engine.scene.load(sceneUri = sceneUri)

    /**
     * A helper function that observes the edit mode of the the editor and sets extra canvas insets.
     *
     * @param extraInsets the extra insets to be set whenever edit mode changes.
     * @param callback callback that is invoked whenever the edit mode changes.
     */
    @OptIn(ExperimentalCoroutinesApi::class, UnstableEditorApi::class)
    suspend fun observeEditorEditMode(
        `_`: Nothing = nothing,
        extraInsets: (String) -> Insets = { editMode ->
            Insets(value = if (editMode == "Crop") 24.dp else 16.dp)
        },
        callback: suspend (String) -> Unit = {},
    ) {
        editorContext.engine.editor.onStateChanged()
            .map { editorContext.engine.editor.getEditMode() }
            .onStart { emit(editorContext.engine.editor.getEditMode()) }
            .distinctUntilChanged()
            .onEach { callback(it) }
            .flatMapLatest { editMode ->
                val state = editorContext.state.value
                val oldExtraInsets = state.extraInsets
                val newExtraInsets = extraInsets(editMode)
                if (oldExtraInsets == newExtraInsets || state.activeSheet == null) {
                    flowOf(newExtraInsets)
                } else {
                    val diff = newExtraInsets - oldExtraInsets
                    editorContext.state
                        .mapNotNull { it.activeSheetState }
                        .flatMapLatest { activeSheetState -> snapshotFlow { activeSheetState.progress } }
                        .filterNotNull()
                        .map { oldExtraInsets + diff * it }
                }
            }
            .collect {
                editorContext.eventHandler.send(event = EditorEvent.Insets.SetExtra(it))
            }
    }

    /**
     * A helper function that exports the [block].
     *
     * @param block the design block that should be exported.
     * @param mimeType the mime type to export to.
     * @param preExport the block that should be run right before export on the background engine.
     * @return the exported content as [ByteBuffer].
     */
    suspend fun export(
        `_`: Nothing = nothing,
        block: DesignBlock = requireNotNull(editorContext.engine.scene.get()),
        mimeType: MimeType = MimeType.PDF,
        preExport: suspend Engine.() -> Unit = {
            // The engine instance is background engine here and has nothing to do with editorContext.engine.
            this.scene.getPages().forEach {
                this.block.setScopeEnabled(it, key = "layer/visibility", enabled = true)
                this.block.setVisible(it, visible = true)
            }
        },
    ): ByteBuffer = editorContext.engine.block.export(
        block = block,
        mimeType = mimeType,
        onPreExport = preExport,
    )

    /**
     * The format of the running export that the user chose in the list of
     * [ly.img.editor.core.component.rememberExport], or [default] when the export started otherwise.
     *
     * @param default the format to export when the user chose none.
     * @return the format to export.
     */
    fun exportFormat(default: ExportFormat): ExportFormat = editorContext.state.value.exportFormat ?: default

    /**
     * A helper function that exports the [block] in an image or PDF [format], such as the
     * [ly.img.editor.core.state.EditorState.exportFormat] that the user chose in the list of
     * [ly.img.editor.core.component.rememberExport].
     *
     * @param block the design block that should be exported.
     * @param format the format to export to.
     * @param preExport the block that should be run right before export on the background engine.
     * @return the exported content as [ByteBuffer].
     */
    suspend fun export(
        `_`: Nothing = nothing,
        block: DesignBlock = requireNotNull(editorContext.engine.scene.get()),
        format: ExportFormat,
        preExport: suspend Engine.() -> Unit = {
            // The engine instance is background engine here and has nothing to do with editorContext.engine.
            this.scene.getPages().forEach {
                this.block.setScopeEnabled(it, key = "layer/visibility", enabled = true)
                this.block.setVisible(it, visible = true)
            }
        },
    ): ByteBuffer = editorContext.engine.block.export(
        block = block,
        mimeType = format.mimeType,
        onPreExport = preExport,
    )

    /**
     * A helper function that writes [byteBuffer] into a file.
     *
     * @param byteBuffer the data that should be written in the temporary file.
     * @param mimeType the mime type of the file. Note that it is used to derive the extension of the newly created file.
     * @param file the file that should be written to.
     * @return a file with the content of [byteBuffer].
     */
    suspend fun writeToFile(
        `_`: Nothing = nothing,
        byteBuffer: ByteBuffer,
        mimeType: MimeType = MimeType.PDF,
        file: suspend () -> File = {
            val extension = "." + mimeType.key.split("/").last()
            File.createTempFile(UUID.randomUUID().toString(), extension)
        },
    ): File = withContext(Dispatchers.IO) {
        file().apply {
            outputStream().use { it.channel.write(byteBuffer) }
        }
    }

    /**
     * A helper function that writes [byteBuffer] into a file with the extension of [format].
     *
     * @param byteBuffer the data that should be written in the temporary file.
     * @param format the format of the data. Its extension names the newly created file.
     * @return a file with the content of [byteBuffer].
     */
    suspend fun writeToFile(
        `_`: Nothing = nothing,
        byteBuffer: ByteBuffer,
        format: ExportFormat,
    ): File = writeToFile(
        byteBuffer = byteBuffer,
        file = { File.createTempFile(UUID.randomUUID().toString(), ".${format.extension}") },
    )

    /**
     * A helper function that opens a system dialog to share the [file].
     * Note that the uri of the [file] is resolved on a background thread, therefore the system dialog is opened
     * asynchronously. If the uri resolution fails, the [error] state is set instead of throwing.
     *
     * @param authority the authority of [FileProvider] defined in a <provider> element in your app's manifest.
     * @param file the file that should be shared.
     * @param mimeType the mime type of the file that is used to open the system dialog.
     */
    fun shareFile(
        `_`: Nothing = nothing,
        authority: String = "${editorContext.activity.packageName}.ly.img.editor.fileprovider",
        file: File,
        mimeType: MimeType,
    ) = shareFileOfType(authority = authority, file = file, mimeType = mimeType.key)

    /**
     * A helper function that opens a system dialog to share the [file] in an export [format].
     * Note that the uri of the [file] is resolved on a background thread, therefore the system dialog is opened
     * asynchronously. If the uri resolution fails, the [error] state is set instead of throwing.
     *
     * @param authority the authority of [FileProvider] defined in a <provider> element in your app's manifest.
     * @param file the file that should be shared.
     * @param format the format of the file that is used to open the system dialog.
     */
    fun shareFile(
        `_`: Nothing = nothing,
        authority: String = "${editorContext.activity.packageName}.ly.img.editor.fileprovider",
        file: File,
        format: ExportFormat,
    ) = shareFileOfType(authority = authority, file = file, mimeType = format.mimeType)

    private fun shareFileOfType(
        authority: String,
        file: File,
        mimeType: String,
    ) {
        editorContext.coroutineScope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    FileProvider.getUriForFile(editorContext.activity, authority, file)
                }
                shareUriOfType(uri = uri, mimeType = mimeType)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                error = exception
            }
        }
    }

    /**
     * A helper function that opens a system dialog to share the [uri].
     *
     * @param uri the uri that should be shared.
     * @param mimeType the mime type of the content of the uri that is used to open the system dialog.
     */
    fun shareUri(
        `_`: Nothing = nothing,
        uri: Uri,
        mimeType: MimeType,
    ) = shareUriOfType(uri = uri, mimeType = mimeType.key)

    private fun shareUriOfType(
        uri: Uri,
        mimeType: String,
    ) {
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
        }
        editorContext.activity.startActivity(Intent.createChooser(shareIntent, null))
    }

    /**
     * A helper function that:
     * 1. Closes the editor if the editor history is empty.
     * 2. Shows confirmation dialog if the editor history is not empty.
     */
    fun showConfirmationOrCloseEditor() {
        if (editorContext.engine.editor.canUndo()) {
            showCloseConfirmationDialog = true
        } else {
            editorContext.eventHandler.send(event = EditorEvent.CloseEditor())
        }
    }

    /**
     * A helper function that renders the overlay based on [showLoading], [showCloseConfirmationDialog] and [error] state objects.
     *
     * @param backHandler the back handler logic.
     * @param loading the loading overlay logic.
     * @param errorDialog the error dialog logic.
     * @param closeConfirmationDialog the close confirmation dialog logic.
     * @param minimumVideoDurationDialog the logic of the dialog that blocks a video export below the minimum duration.
     */
    @OptIn(UnstableEditorApi::class)
    @Composable
    fun Overlay(
        `_`: Nothing = nothing,
        backHandler: @Composable () -> Unit = {
            val isBackHandlerEnabled by remember {
                combine(
                    editorContext.engine.editor.onHistoryUpdatedWithKind().map {
                        editorContext.engine.editor.canUndo()
                    },
                    editorContext.state.map { it.isBackHandlerEnabled },
                ) { canUndo, isBackHandlerEnabled ->
                    canUndo && !isBackHandlerEnabled
                }
            }.collectAsState(false)

            BackHandler(isBackHandlerEnabled) {
                editorContext.eventHandler.send(EditorEvent.OnClose())
            }
        },
        loading: @Composable () -> Unit = {
            if (showLoading) {
                Loading()
            }
        },
        errorDialog: @Composable () -> Unit = {
            this@BasicConfigurationBuilder.error?.let {
                ErrorDialog(throwable = it)
            }
        },
        closeConfirmationDialog: @Composable () -> Unit = {
            if (showCloseConfirmationDialog) {
                CloseConfirmationDialog()
            }
        },
        minimumVideoDurationDialog: @Composable () -> Unit = {
            this@BasicConfigurationBuilder.minimumVideoDurationDialog?.let {
                MinimumVideoDurationDialog(minimumDuration = it)
            }
        },
        `__`: Nothing = nothing,
    ) {
        backHandler()
        loading()
        errorDialog()
        closeConfirmationDialog()
        minimumVideoDurationDialog()
    }

    /**
     * A helper composable function for displaying a loading overlay.
     *
     * @param onDismissRequest executes when the user tries to dismiss the dialog.
     * @param properties the properties of the dialog.
     * @param content the content of the dialog.
     */
    @Composable
    fun Loading(
        `_`: Nothing = nothing,
        onDismissRequest: () -> Unit = {},
        properties: DialogProperties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        content: @Composable () -> Unit = {
            CircularProgressIndicator(
                modifier = Modifier.testTag("MainLoading"),
                color = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) {
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = properties,
            content = content,
        )
    }

    /**
     * A helper composable function for displaying a dialog when there is not internet.
     *
     * @param modifier the modifier to apply to the dialog.
     * @param icon the icon to display in the dialog.
     * @param title the title of the dialog.
     * @param text the text of the dialog.
     * @param confirmButton the confirm button of the dialog.
     * @param dismissButton the dismiss button of the dialog.
     * @param onDismissRequest executes when the user tries to dismiss the dialog.
     * @param properties the properties of the dialog.
     */
    @Composable
    fun NoInternetDialog(
        `_`: Nothing = nothing,
        modifier: Modifier = Modifier,
        icon: @Composable (() -> Unit)? = {
            Icon(imageVector = IconPack.WifiCancel, contentDescription = null)
        },
        title: @Composable (() -> Unit)? = {
            Text(text = stringResource(R.string.ly_img_editor_dialog_no_internet_title))
        },
        text: @Composable (() -> Unit)? = {
            Text(text = stringResource(R.string.ly_img_editor_dialog_no_internet_text))
        },
        confirmButton: @Composable () -> Unit = {
            TextButton(
                onClick = {
                    showLoading = false
                    editorContext.eventHandler.send(EditorEvent.CloseEditor(EditorException(EditorException.Code.NO_INTERNET)))
                },
            ) {
                Text(stringResource(R.string.ly_img_editor_dialog_no_internet_button_confirm))
            }
        },
        dismissButton: @Composable (() -> Unit)? = null,
        onDismissRequest: () -> Unit = {},
        properties: DialogProperties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        `__`: Nothing = nothing,
    ) {
        AlertDialog(
            modifier = modifier,
            icon = icon,
            title = title,
            text = text,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            onDismissRequest = onDismissRequest,
            properties = properties,
        )
    }

    /**
     * A helper composable function for displaying a dialog when the editor captures a [throwable].
     *
     * @param throwable the throwable that was thrown.
     * @param modifier the modifier to apply to the dialog.
     * @param icon the icon to display in the dialog.
     * @param title the title of the dialog. By default, "Engine error" for an [EngineException] and "Error" for
     * any other throwable.
     * @param text the text of the dialog. By default, the resolved copy of an [EngineException], and generic
     * wording for any other throwable, so its raw message never reaches the user.
     * @param confirmButton the confirm button of the dialog.
     * @param dismissButton the dismiss button of the dialog.
     * @param onDismissRequest executes when the user tries to dismiss the dialog.
     * @param properties the properties of the dialog.
     */
    @Composable
    fun ErrorDialog(
        `_`: Nothing = nothing,
        throwable: Throwable,
        modifier: Modifier = Modifier,
        icon: @Composable (() -> Unit)? = null,
        title: @Composable (() -> Unit)? = {
            val title = if (throwable is EngineException) {
                R.string.ly_img_editor_dialog_error_title
            } else {
                R.string.ly_img_editor_dialog_error_generic_title
            }
            Text(text = stringResource(title))
        },
        text: @Composable (() -> Unit)? = {
            Text(
                text = if (throwable is EngineException) {
                    throwable.getDisplayMessage(LocalContext.current)
                } else {
                    stringResource(R.string.ly_img_editor_error_generic)
                },
            )
        },
        confirmButton: @Composable () -> Unit = {
            TextButton(
                onClick = {
                    error = null
                    editorContext.eventHandler.send(EditorEvent.CloseEditor(throwable))
                },
            ) {
                Text(stringResource(R.string.ly_img_editor_dialog_error_confirm_text))
            }
        },
        dismissButton: @Composable (() -> Unit)? = null,
        onDismissRequest: () -> Unit = {},
        properties: DialogProperties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        `__`: Nothing = nothing,
    ) {
        AlertDialog(
            modifier = modifier,
            icon = icon,
            title = title,
            text = text,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            onDismissRequest = onDismissRequest,
            properties = properties,
        )
    }

    /**
     * A helper composable function for displaying a confirmation dialog when closing the editor.
     *
     * @param modifier the modifier to apply to the dialog.
     * @param icon the icon to display in the dialog.
     * @param title the title of the dialog.
     * @param text the text of the dialog.
     * @param confirmButton the confirm button of the dialog.
     * @param dismissButton the dismiss button of the dialog.
     * @param onDismissRequest executes when the user tries to dismiss the dialog.
     * @param properties the properties of the dialog.
     */
    @Composable
    fun CloseConfirmationDialog(
        `_`: Nothing = nothing,
        modifier: Modifier = Modifier,
        icon: @Composable (() -> Unit)? = {
            Icon(imageVector = IconPack.CloudAlertOutline, contentDescription = null)
        },
        title: @Composable (() -> Unit)? = {
            Text(text = stringResource(R.string.ly_img_editor_dialog_close_confirm_title))
        },
        text: @Composable (() -> Unit)? = {
            Text(text = stringResource(R.string.ly_img_editor_dialog_close_confirm_text))
        },
        onDismissRequest: () -> Unit = {
            showCloseConfirmationDialog = false
        },
        confirmButton: @Composable () -> Unit = {
            TextButton(
                onClick = {
                    onDismissRequest()
                    editorContext.eventHandler.send(EditorEvent.CloseEditor())
                },
            ) {
                Text(stringResource(R.string.ly_img_editor_dialog_close_confirm_button_confirm))
            }
        },
        dismissButton: @Composable (() -> Unit)? = {
            TextButton(
                onClick = onDismissRequest,
            ) {
                Text(stringResource(R.string.ly_img_editor_dialog_close_confirm_button_dismiss))
            }
        },
        properties: DialogProperties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        `__`: Nothing = nothing,
    ) {
        AlertDialog(
            modifier = modifier,
            icon = icon,
            title = title,
            text = text,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            onDismissRequest = onDismissRequest,
            properties = properties,
        )
    }

    /**
     * A helper composable function for displaying a dialog when a video is shorter than the minimum duration.
     *
     * @param minimumDuration the minimum duration that the dialog shows.
     * @param modifier the modifier to apply to the dialog.
     * @param title the title of the dialog.
     * @param text the text of the dialog.
     * @param onDismissRequest executes when the user tries to dismiss the dialog.
     * @param confirmButton the confirm button of the dialog.
     * @param properties the properties of the dialog.
     */
    @UnstableEditorApi
    @Composable
    fun MinimumVideoDurationDialog(
        minimumDuration: Duration,
        `_`: Nothing = nothing,
        modifier: Modifier = Modifier,
        title: @Composable (() -> Unit)? = {
            Text(text = stringResource(R.string.ly_img_editor_dialog_video_min_length_title))
        },
        text: @Composable (() -> Unit)? = {
            Text(text = stringResource(R.string.ly_img_editor_dialog_video_min_length_text, minimumDuration.formatForClip()))
        },
        onDismissRequest: () -> Unit = {
            minimumVideoDurationDialog = null
        },
        confirmButton: @Composable () -> Unit = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.ly_img_editor_dialog_video_min_length_button))
            }
        },
        properties: DialogProperties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
        `__`: Nothing = nothing,
    ) {
        AlertDialog(
            modifier = modifier,
            title = title,
            text = text,
            confirmButton = confirmButton,
            onDismissRequest = onDismissRequest,
            properties = properties,
        )
    }

    companion object {
        /**
         * The key to find the [BasicConfigurationBuilder.systemGalleryConfiguration] state property.
         */
        const val KEY_STATE_SYSTEM_GALLERY_CONFIGURATION = "ly.img.editor.state.systemGalleryConfiguration"

        /**
         * The key to find the [BasicConfigurationBuilder.showLoading] state property.
         */
        const val KEY_STATE_SHOW_LOADING = "ly.img.editor.state.showLoading"

        /**
         * The key to find the [BasicConfigurationBuilder.showCloseConfirmationDialog] state property.
         */
        const val KEY_STATE_SHOW_CONFIRMATION_DIALOG = "ly.img.editor.state.showCloseConfirmationDialog"

        /**
         * The key to find the [BasicConfigurationBuilder.error] state property.
         */
        const val KEY_STATE_ERROR = "ly.img.editor.state.error"

        /**
         * The key to find the [BasicConfigurationBuilder.minimumVideoDurationDialog] state property.
         */
        const val KEY_STATE_MINIMUM_VIDEO_DURATION_DIALOG = "ly.img.editor.state.minimumVideoDurationDialog"
    }
}
