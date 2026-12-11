package ly.img.editor.base.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import ly.img.editor.base.clipboard.ClipboardActions
import ly.img.editor.base.clipboard.ClipboardEvent
import ly.img.editor.base.clipboard.ClipboardFocus
import ly.img.editor.base.clipboard.ClipboardMenu
import ly.img.editor.base.clipboard.clipboardShortcuts
import ly.img.editor.base.components.EditingTextCard
import ly.img.editor.base.dock.AdjustmentSheetContent
import ly.img.editor.base.dock.CustomBottomSheetContent
import ly.img.editor.base.dock.EffectSheetContent
import ly.img.editor.base.dock.FillStrokeBottomSheetContent
import ly.img.editor.base.dock.FormatBottomSheetContent
import ly.img.editor.base.dock.LayerBottomSheetContent
import ly.img.editor.base.dock.LibraryAddBottomSheetContent
import ly.img.editor.base.dock.LibraryReplaceBottomSheetContent
import ly.img.editor.base.dock.LibraryTabsBottomSheetContent
import ly.img.editor.base.dock.OptionsBottomSheetContent
import ly.img.editor.base.dock.options.adjustment.AdjustmentOptionsSheet
import ly.img.editor.base.dock.options.animation.AnimationBottomSheetContent
import ly.img.editor.base.dock.options.animation.AnimationSheet
import ly.img.editor.base.dock.options.captions.CaptionStyleBottomSheetContent
import ly.img.editor.base.dock.options.captions.CaptionStyleSheet
import ly.img.editor.base.dock.options.captions.CaptionsBottomSheetContent
import ly.img.editor.base.dock.options.captions.CaptionsSheet
import ly.img.editor.base.dock.options.colors.ColorsBottomSheetContent
import ly.img.editor.base.dock.options.colors.ColorsSheet
import ly.img.editor.base.dock.options.crop.CropBottomSheetContent
import ly.img.editor.base.dock.options.crop.CropSheet
import ly.img.editor.base.dock.options.effect.EffectSelectionSheet
import ly.img.editor.base.dock.options.fillstroke.FillStrokeOptionsSheet
import ly.img.editor.base.dock.options.font.FontBottomSheetContent
import ly.img.editor.base.dock.options.font.FontSheet
import ly.img.editor.base.dock.options.fontSize.FontSizeBottomSheetContent
import ly.img.editor.base.dock.options.fontSize.FontSizeSheet
import ly.img.editor.base.dock.options.format.FormatOptionsSheet
import ly.img.editor.base.dock.options.layer.LayerOptionsSheet
import ly.img.editor.base.dock.options.reorder.ReorderBottomSheetContent
import ly.img.editor.base.dock.options.reorder.ReorderSheet
import ly.img.editor.base.dock.options.shapeoptions.ShapeOptionsSheet
import ly.img.editor.base.dock.options.speed.SpeedBottomSheetContent
import ly.img.editor.base.dock.options.speed.SpeedSheet
import ly.img.editor.base.dock.options.textBackground.TextBackgroundBottomSheet
import ly.img.editor.base.dock.options.textBackground.TextBackgroundBottomSheetContent
import ly.img.editor.base.dock.options.textHighlight.TextHighlightBottomSheetContent
import ly.img.editor.base.dock.options.textHighlight.TextHighlightOptionsSheet
import ly.img.editor.base.dock.options.textonpath.TextOnPathBottomSheetContent
import ly.img.editor.base.dock.options.textonpath.TextOnPathSheet
import ly.img.editor.base.dock.options.transition.TransitionBottomSheetContent
import ly.img.editor.base.dock.options.transition.TransitionSheet
import ly.img.editor.base.dock.options.volume.VolumeBottomSheetContent
import ly.img.editor.base.dock.options.volume.VolumeSheet
import ly.img.editor.base.engine.EngineCanvasView
import ly.img.editor.compose.bottomsheet.ModalBottomSheetDefaults
import ly.img.editor.compose.bottomsheet.ModalBottomSheetLayout
import ly.img.editor.compose.bottomsheet.ModalBottomSheetState
import ly.img.editor.compose.bottomsheet.rememberModalBottomSheetState
import ly.img.editor.core.EditorScope
import ly.img.editor.core.R
import ly.img.editor.core.UnstableEditorApi
import ly.img.editor.core.component.EditorComponent
import ly.img.editor.core.compose.rememberLastValue
import ly.img.editor.core.configuration.EditorConfiguration
import ly.img.editor.core.configuration.EditorLayout
import ly.img.editor.core.engine.EngineRenderTarget
import ly.img.editor.core.event.EditorEvent
import ly.img.editor.core.getDisplayMessage
import ly.img.editor.core.iconpack.Close
import ly.img.editor.core.iconpack.IconPack
import ly.img.editor.core.navbar.SystemNavBar
import ly.img.editor.core.sheet.SheetStyle
import ly.img.editor.core.sheet.SheetType
import ly.img.editor.core.sheet.SheetValue
import ly.img.editor.core.theme.surface1
import ly.img.editor.core.theme.surface2
import ly.img.editor.core.ui.AnyComposable
import ly.img.editor.core.ui.UiDefaults
import ly.img.editor.core.ui.library.AddLibrarySheet
import ly.img.editor.core.ui.library.AddLibraryTabsSheet
import ly.img.editor.core.ui.library.ReplaceLibrarySheet
import ly.img.editor.core.ui.permissions.PermissionManager.Companion.hasCameraPermission
import ly.img.editor.core.ui.permissions.PermissionManager.Companion.hasCameraPermissionInManifest
import ly.img.editor.core.ui.permissions.PermissionsView
import ly.img.editor.core.ui.sheet.Sheet
import ly.img.editor.core.ui.utils.activity
import ly.img.editor.core.ui.utils.lifecycle.LifecycleEventEffect
import ly.img.editor.core.ui.utils.toPx
import ly.img.engine.EngineException

// The top corners of a sheet, and of the inspector bar in the side-by-side column.
private val SheetCornerRadius = 28.dp

@OptIn(FlowPreview::class, UnstableEditorApi::class)
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun EditorScope.EditorUi(
    configuration: EditorConfiguration,
    renderTarget: EngineRenderTarget,
    uiState: EditorUiViewState,
) {
    val viewModel = viewModel<EditorUiViewModel>()
    // Passing onEvent via params causes unnecessary recompositions which affects performance.
    // Reason is unknown.
    val onEvent = remember(viewModel) { { event: EditorEvent -> viewModel.send(event) } }
    val uiScope = rememberCoroutineScope()
    val bottomSheetContent by viewModel.bottomSheetContent.collectAsState()
    val snackBarHostState = remember { SnackbarHostState() }
    var sheetStyle by remember(bottomSheetContent?.type) { mutableStateOf(bottomSheetContent?.type?.style) }
    // The view model resolves the layout, so the column here and the timeline inside it switch on the same frame.
    val isSideBySide by editorContext.isSideBySideAsState()
    val editorHeight by remember(editorContext) {
        editorContext.state.map { it.dimensions.editor.height }.distinctUntilChanged()
    }.collectAsState(initial = editorContext.state.value.dimensions.editor.height)
    var contentPadding by remember {
        mutableStateOf<PaddingValues?>(null)
    }
    val navigationBarHeight = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    // The column sheet moves below the status bar and the navigation bar, which is the Scaffold's top padding.
    val isShortColumn = isSideBySide &&
        isShortSideBySideColumn(
            sheetAreaHeight = editorHeight - WindowInsets.statusBars.asPaddingValues().calculateTopPadding() -
                (contentPadding?.calculateTopPadding() ?: 0.dp),
            bottomSystemInset = navigationBarHeight,
        )
    // The style that the sheet shows with. A rotation with a sheet open can change it, so the sheet state keys on it.
    val shownSheetStyle = remember(sheetStyle, isShortColumn) {
        sheetStyle?.let { if (isShortColumn) it.inShortSideBySideColumn() else it }
    }
    val bottomSheetState = rememberLastValue<ModalBottomSheetState>(shownSheetStyle) {
        val internalSheetStyle = shownSheetStyle
        val initialValue = when {
            internalSheetStyle == null -> SheetValue.Hidden
            internalSheetStyle.isHalfExpandingEnabled && internalSheetStyle.isHalfExpandedInitially -> SheetValue.HalfExpanded
            else -> SheetValue.Expanded
        }
        if (isValueSet) {
            ModalBottomSheetState(
                swipeableState = lastValue.swipeableState,
                isSkipHalfExpanded = internalSheetStyle?.isHalfExpandingEnabled?.not() ?: true,
            )
        } else {
            ModalBottomSheetState(
                initialValue = if (internalSheetStyle?.animateInitialValue == true) SheetValue.Hidden else initialValue,
                isSkipHalfExpanded = internalSheetStyle?.isHalfExpandingEnabled?.not() ?: true,
            )
        }.also {
            viewModel.send(Event.OnBottomSheetStateChange(state = it.swipeableState))
        }
    }

    val isBackHandlerEnabledFlow = remember { editorContext.state.map { it.isBackHandlerEnabled } }
    val isBackHandlerEnabled by isBackHandlerEnabledFlow.collectAsState(false)
    BackHandler(isBackHandlerEnabled) {
        viewModel.send(
            Event.OnBackPress(
                bottomSheetOffset = bottomSheetState.swipeableState.offset ?: Float.MAX_VALUE,
                bottomSheetMaxOffset = bottomSheetState.swipeableState.maxOffset,
            ),
        )
    }
    LaunchedEffect(bottomSheetContent?.type) {
        if (bottomSheetContent == null && bottomSheetState.isVisible) bottomSheetState.snapTo(SheetValue.Hidden)
        val style = shownSheetStyle
        if (bottomSheetContent != null && style?.animateInitialValue == true) {
            // The half anchor is missing when the shown style has no half expansion, and halfExpand() then does nothing.
            if (style.isHalfExpandingEnabled && style.isHalfExpandedInitially) {
                bottomSheetState.halfExpand()
            } else {
                bottomSheetState.expand()
            }
        }
    }

    var anyComposable: AnyComposable? by remember {
        mutableStateOf(null)
    }

    val surfaceColor = colorScheme.surface
    val sheetColor = UiDefaults.sheetColor
    val canvasColor = colorScheme.surface1
    // The library tab bar and the pages dock paint surface2, so the system navigation bar continues them.
    val libraryColor = colorScheme.surface2
    var navigationBarColor by remember {
        mutableStateOf(surfaceColor)
    }
    var navigationBarHeightPx by remember {
        mutableStateOf(0F)
    }
    navigationBarHeightPx = navigationBarHeight.toPx()
    val activity = requireNotNull(LocalContext.current.activity) {
        "Unable to find the activity. This is an internal error. Please report this issue."
    }
    val oneDpInPx = 1.dp.toPx()
    val currentPagesState by rememberUpdatedState(uiState.pagesState)
    val pageTransition = remember(viewModel, activity) {
        PageOverviewTransition(viewModel.engine, uiScope, onError = { viewModel.send(Event.OnError(it)) }) {
            activity.findViewById(ly.img.editor.base.R.id.editor_render_view)
        }
    }
    LifecycleEventEffect(event = Lifecycle.Event.ON_PAUSE) {
        pageTransition.cancel()
        viewModel.send(Event.OnPause)
    }
    DisposableEffect(viewModel, pageTransition) {
        viewModel.animatePageOverview = { entering, changeMode ->
            if (entering == null) {
                pageTransition.cancel()
                changeMode()
            } else {
                pageTransition.start(entering, currentPagesState, changeMode)
            }
        }
        onDispose {
            viewModel.animatePageOverview = null
            pageTransition.cancel()
        }
    }
    LaunchedEffect(bottomSheetState) {
        val swipeableState = bottomSheetState.swipeableState
        launch {
            // Reset bottomSheetContent
            // The debounce is added to avoid the situation when another block is selected
            // This is needed because there is no other way currently to figure out when the bottom sheet has been dismissed by dragging
            snapshotFlow { swipeableState.offset }
                .debounce(16)
                .collect { offset ->
                    bottomSheetContent?.let {
                        if (swipeableState.offset == swipeableState.maxOffset &&
                            swipeableState.targetValue == SheetValue.Hidden
                        ) {
                            viewModel.send(EditorEvent.Sheet.OnClosed(it.type))
                        }
                        if (offset == 0F && swipeableState.currentValue == SheetValue.Expanded) {
                            viewModel.send(EditorEvent.Sheet.OnExpanded(it.type))
                        }
                        if (offset == swipeableState.maxOffset / 2 && swipeableState.currentValue == SheetValue.HalfExpanded) {
                            viewModel.send(EditorEvent.Sheet.OnHalfExpanded(it.type))
                        }
                    }
                }
        }
        launch {
            snapshotFlow { swipeableState.offset }.collectLatest { offset ->
                if (offset == null) return@collectLatest
                if (swipeableState.maxOffset == 0F) return@collectLatest
                val bottomSheetHeight =
                    ((swipeableState.maxOffset - offset).coerceAtMost(0.7f * swipeableState.maxOffset) - navigationBarHeightPx)
                        .coerceAtLeast(0F)
                val bottomSheetHeightInDp = bottomSheetHeight / oneDpInPx
                val bottomSheetMaxHeightInDp = (swipeableState.contentHeight - navigationBarHeightPx).coerceAtLeast(0F) / oneDpInPx
                viewModel.send(Event.OnBottomSheetHeightChange(bottomSheetHeightInDp, bottomSheetMaxHeightInDp))
            }
        }
    }

    val scrimBottomSheetState = rememberModalBottomSheetState(SheetValue.Hidden)

    val showScrimBottomSheet = remember {
        { composable: AnyComposable ->
            anyComposable = composable
            uiScope.launch {
                // FIXME: Without the delay, the bottom sheet state change does not animate. My hypothesis is that setting the
                //  anyComposable causes a re-composition in the middle of the animation which cancels the animation(?)
                delay(16)
                scrimBottomSheetState.show()
            }
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { scrimBottomSheetState.isVisible }.collectLatest {
            if (!it) anyComposable = null
        }
    }

    var showCameraPermissionsView by remember { mutableStateOf(false) }
    // A short column shows the sheet without the half step of its style. The sheet has no anchor for that step, so a
    // move to it would set the value and leave the sheet in place.
    val expandsInsteadOfHalf by rememberUpdatedState(isShortColumn && sheetStyle?.isHalfExpandingEnabled == true)
    LaunchedEffect(bottomSheetState) {
        viewModel.uiEvent.collect {
            when (it) {
                is SingleEvent.ChangeSheetState -> {
                    val state = if (it.state == SheetValue.HalfExpanded && expandsInsteadOfHalf) SheetValue.Expanded else it.state
                    uiScope.launch {
                        if (it.animate) {
                            bottomSheetState.animateTo(state)
                        } else {
                            bottomSheetState.snapTo(state)
                        }
                    }
                }

                SingleEvent.HideScrimSheet -> {
                    uiScope.launch {
                        scrimBottomSheetState.hide()
                    }
                }

                is SingleEvent.Snackbar -> {
                    uiScope.launch {
                        snackBarHostState.showSnackbar(
                            // stringResource() doesn't work inside of a LaunchedEffect as it is not a composable
                            message = activity.resources.getString(it.text),
                            duration = it.duration,
                        )
                    }
                }

                is SingleEvent.SnackbarError -> {
                    uiScope.launch {
                        snackBarHostState.showSnackbar(
                            message = (it.throwable as? EngineException)?.getDisplayMessage(activity)
                                ?: activity.resources.getString(R.string.ly_img_editor_error_generic),
                            duration = it.duration,
                        )
                    }
                }
                else -> {}
            }
        }
    }
    var isOverlayVisible by remember { mutableStateOf(false) }
    val openContract = rememberSaveable(
        inputs = arrayOf(uiState.openContract),
        saver = Saver(
            save = {
                EditorEvent.LaunchContract.current = it
                true
            },
            restore = {
                EditorEvent.LaunchContract.current.also {
                    EditorEvent.LaunchContract.current = null
                }
            },
        ),
    ) { uiState.openContract }
    val contract = openContract.contract

    @Suppress("UNCHECKED_CAST")
    val launcher = rememberLauncherForActivityResult(openContract.contract) { result ->
        (openContract.onOutput as? EditorScope.(Any?) -> Unit)?.let {
            viewModel.send(
                Event.OnLaunchContractResult(
                    onResult = it,
                    editorScope = this,
                    result = result,
                ),
            )
        }
    } as ManagedActivityResultLauncher<Any?, Any?>

    fun launchContract() {
        if (contract is DummyContract) return
        if (openContract.launched) return
        openContract.launched = true
        try {
            launcher.launch(openContract.input)
        } catch (e: ActivityNotFoundException) {
            viewModel.send(Event.OnToast(R.string.ly_img_editor_error_activity_not_found))
        }
    }
    LaunchedEffect(contract) {
        val isSystemCameraContract = contract is ActivityResultContracts.CaptureVideo ||
            contract is ActivityResultContracts.TakePicture
        if (isSystemCameraContract && activity.hasCameraPermissionInManifest() && !activity.hasCameraPermission()) {
            showCameraPermissionsView = true
        } else {
            launchContract()
        }
    }

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val hasBottomPanel = configuration.bottomPanel?.visible == true
    // A removed panel reports no size, and a panel that hides side by side switches the editor to stacked, so both would
    // keep their last height. Launched before the layout change. A stacked hide reports its sizes itself, and a 0 here
    // would make its exit animation jump.
    val resetsBottomPanelSize = configuration.bottomPanel == null || isSideBySide
    LaunchedEffect(hasBottomPanel) {
        if (!hasBottomPanel && resetsBottomPanelSize) viewModel.send(Event.OnBottomPanelSizeChange(0F, 0F))
    }
    LaunchedEffect(configuration.layout, isRtl, hasBottomPanel) {
        viewModel.send(Event.OnLayoutChange(layout = configuration.layout, isRtl = isRtl, hasBottomPanel = hasBottomPanel))
    }
    val columnWidth by remember(editorContext) {
        editorContext.state.map { sideBySideColumnWidth(it.dimensions.editor) }.distinctUntilChanged()
    }.collectAsState(initial = sideBySideColumnWidth(editorContext.state.value.dimensions.editor))

    // The view model outlives an activity recreation and keeps the layout of the old size until this editor reports its
    // own. Where side by side is configured, the panel and the dock wait for that report, otherwise a rotation that
    // switches the layout mounts them twice. A stacked configuration has one layout, so it composes them at once.
    var hasReportedSize by remember { mutableStateOf(false) }
    val showsPanelAndDock = uiState.isSceneLoaded && (hasReportedSize || configuration.layout != EditorLayout.SIDE_BY_SIDE)

    Box(
        modifier = Modifier
            .background(colorScheme.surface)
            .onSizeChanged {
                viewModel.send(Event.OnEditorSizeChange(it.width / oneDpInPx, it.height / oneDpInPx))
                hasReportedSize = true
            },
    ) {
        // Side by side, both sheets cover only the column, so the canvas stays visible beside them. The scrim of the
        // asset-details layer still covers the whole editor, so the layer stays modal, as in stacked.
        val sheetEndWidth = if (isSideBySide) columnWidth else Dp.Unspecified
        ModalBottomSheetLayout(
            sheetState = scrimBottomSheetState,
            // Side by side, both sheets share the Scaffold's end edge, which its navigationBarsPadding() moves in by a
            // side bar. The padding consumes that inset, so the Scaffold does not pad it twice.
            modifier = if (isSideBySide) {
                Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
            } else {
                Modifier
            },
            sheetContent = {
                anyComposable?.Content()
            },
            sheetBackgroundColor = sheetColor,
            scrimEnabled = true,
            sheetEndWidth = sheetEndWidth,
            sheetShape = RoundedCornerShape(
                topStart = SheetCornerRadius,
                topEnd = SheetCornerRadius,
                bottomEnd = 0.0.dp,
                bottomStart = 0.0.dp,
            ),
        ) {
            val cornerRadius = if (bottomSheetState.swipeableState.offset != 0f) SheetCornerRadius else 0.dp
            val sheetElevation = if (bottomSheetState.swipeableState.offset != 0f) ModalBottomSheetDefaults.Elevation else 0.dp
            ModalBottomSheetLayout(
                sheetState = bottomSheetState,
                modifier = Modifier.statusBarsPadding(),
                sheetElevation = sheetElevation,
                sheetBackgroundColor = sheetColor,
                sheetEndWidth = sheetEndWidth,
                // The column sits below the navigation bar, and so does its sheet. The Scaffold's top padding is the bar.
                sheetTopInset = if (isSideBySide) contentPadding?.calculateTopPadding() ?: 0.dp else 0.dp,
                sheetContent = {
                    val content = bottomSheetContent
                    if (content != null) {
                        Sheet(style = requireNotNull(shownSheetStyle)) {
                            Column {
                                val onColorPickerActiveChanged = remember {
                                    { active: Boolean ->
                                        sheetStyle = if (active) {
                                            SheetStyle(
                                                maxHeight = null,
                                                isHalfExpandingEnabled = true,
                                                isHalfExpandedInitially = true,
                                                animateInitialValue = false,
                                            )
                                        } else {
                                            val isHalfExpandingEnabled = bottomSheetState.currentValue == SheetValue.HalfExpanded
                                            content.type.style.copy(
                                                isHalfExpandingEnabled = isHalfExpandingEnabled,
                                            )
                                        }
                                    }
                                }
                                if (content !is CustomBottomSheetContent &&
                                    content.type !is SheetType.Voiceover &&
                                    content.type !is SheetType.Captions
                                ) {
                                    Spacer(Modifier.height(8.dp))
                                }
                                when (content) {
                                    is LibraryTabsBottomSheetContent ->
                                        AddLibraryTabsSheet(
                                            swipeableState = bottomSheetState.swipeableState,
                                            onClose = {
                                                viewModel.send(EditorEvent.Sheet.Close(animate = true))
                                            },
                                            onCloseAssetDetails = {
                                                viewModel.send(Event.OnHideScrimSheet)
                                            },
                                            onSearchFocus = {
                                                viewModel.send(EditorEvent.Sheet.Expand(animate = true))
                                            },
                                            showAnyComposable = {
                                                showScrimBottomSheet(it)
                                            },
                                            launchGetContent = { mimeType, uploadAssetSourceType, designBlock ->
                                                viewModel.send(
                                                    Event.OnLaunchGetContent(mimeType, uploadAssetSourceType, designBlock),
                                                )
                                            },
                                            launchCamera = { captureVideo, designBlock ->
                                                viewModel.send(Event.OnSystemCameraClick(captureVideo, designBlock))
                                            },
                                        )
                                    is LibraryAddBottomSheetContent ->
                                        AddLibrarySheet(
                                            libraryCategory = content.libraryCategory,
                                            addToBackgroundTrack = content.addToBackgroundTrack,
                                            onClose = {
                                                viewModel.send(EditorEvent.Sheet.Close(animate = true))
                                            },
                                            onCloseAssetDetails = {
                                                viewModel.send(Event.OnHideScrimSheet)
                                            },
                                            onSearchFocus = {
                                                viewModel.send(EditorEvent.Sheet.Expand(animate = true))
                                            },
                                            showAnyComposable = {
                                                showScrimBottomSheet(it)
                                            },
                                            launchGetContent = { mimeType, uploadAssetSourceType, designBlock ->
                                                Event.OnLaunchGetContent(
                                                    mimeType = mimeType,
                                                    uploadAssetSourceType = uploadAssetSourceType,
                                                    designBlock = designBlock,
                                                    addToBackgroundTrack = content.addToBackgroundTrack,
                                                ).let(onEvent)
                                            },
                                            launchCamera = { captureVideo, designBlock ->
                                                viewModel.send(
                                                    Event.OnSystemCameraClick(
                                                        captureVideo = captureVideo,
                                                        designBlock = designBlock,
                                                        addToBackgroundTrack = content.addToBackgroundTrack,
                                                    ),
                                                )
                                            },
                                        )

                                    is LibraryReplaceBottomSheetContent ->
                                        ReplaceLibrarySheet(
                                            libraryCategory = content.libraryCategory,
                                            designBlock = content.designBlock,
                                            onClose = {
                                                viewModel.send(EditorEvent.Sheet.Close(animate = true))
                                            },
                                            onCloseAssetDetails = {
                                                viewModel.send(Event.OnHideScrimSheet)
                                            },
                                            onSearchFocus = {
                                                viewModel.send(EditorEvent.Sheet.Expand(animate = true))
                                            },
                                            showAnyComposable = {
                                                showScrimBottomSheet(it)
                                            },
                                            launchGetContent = { mimeType, uploadAssetSourceType, designBlock ->
                                                Event.OnLaunchGetContent(
                                                    mimeType = mimeType,
                                                    uploadAssetSourceType = uploadAssetSourceType,
                                                    designBlock = designBlock,
                                                ).let(onEvent)
                                            },
                                            launchCamera = { captureVideo, designBlock ->
                                                viewModel.send(
                                                    Event.OnSystemCameraClick(
                                                        captureVideo = captureVideo,
                                                        designBlock = designBlock,
                                                    ),
                                                )
                                            },
                                        )

                                    is LayerBottomSheetContent -> LayerOptionsSheet(content.uiState, onEvent)
                                    is FillStrokeBottomSheetContent ->
                                        FillStrokeOptionsSheet(
                                            uiState = content.uiState,
                                            onColorPickerActiveChanged = onColorPickerActiveChanged,
                                            onEvent = onEvent,
                                        )
                                    is OptionsBottomSheetContent -> ShapeOptionsSheet(content.uiState, onEvent)
                                    is FormatBottomSheetContent -> FormatOptionsSheet(content.uiState, onEvent)
                                    is CropBottomSheetContent -> CropSheet(content.uiState, onEvent)
                                    is AdjustmentSheetContent -> AdjustmentOptionsSheet(content.uiState, onEvent)
                                    is EffectSheetContent ->
                                        EffectSelectionSheet(
                                            uiState = content.uiState,
                                            onColorPickerActiveChanged = onColorPickerActiveChanged,
                                            onEvent = onEvent,
                                        )
                                    is SpeedBottomSheetContent -> SpeedSheet(content.uiState, onEvent)
                                    is VolumeBottomSheetContent -> VolumeSheet(content.uiState, onEvent)
                                    is ReorderBottomSheetContent -> ReorderSheet(content.timelineState, onEvent)
                                    is AnimationBottomSheetContent -> AnimationSheet(content.uiState, onEvent)
                                    is TransitionBottomSheetContent -> TransitionSheet(
                                        uiState = content.uiState,
                                        onColorPickerActiveChanged = onColorPickerActiveChanged,
                                        onEvent = onEvent,
                                    )
                                    is TextOnPathBottomSheetContent -> TextOnPathSheet(content.uiState, onEvent)
                                    is TextBackgroundBottomSheetContent -> TextBackgroundBottomSheet(
                                        uiState = content.uiState,
                                        onColorPickerActiveChanged = onColorPickerActiveChanged,
                                        onEvent = onEvent,
                                    )
                                    is TextHighlightBottomSheetContent -> TextHighlightOptionsSheet(
                                        uiState = content.uiState,
                                        onColorPickerActiveChanged = onColorPickerActiveChanged,
                                        onEvent = onEvent,
                                    )
                                    is FontBottomSheetContent ->
                                        FontSheet(
                                            uiState = content.uiState,
                                            onEvent = onEvent,
                                        )
                                    is FontSizeBottomSheetContent ->
                                        FontSizeSheet(
                                            uiState = content.uiState,
                                            onEvent = onEvent,
                                        )
                                    is ColorsBottomSheetContent ->
                                        ColorsSheet(
                                            uiState = content.uiState,
                                            onColorPickerActiveChanged = onColorPickerActiveChanged,
                                            onEvent = onEvent,
                                        )
                                    is CaptionsBottomSheetContent ->
                                        CaptionsSheet(
                                            uiState = content.uiState,
                                            onEvent = onEvent,
                                        )
                                    is CaptionStyleBottomSheetContent ->
                                        CaptionStyleSheet(
                                            uiState = content.uiState,
                                            onEvent = onEvent,
                                        )
                                    is CustomBottomSheetContent -> content.content(this@EditorUi)
                                }
                                if (content !is CustomBottomSheetContent &&
                                    content.type !is SheetType.Voiceover &&
                                    content.type !is SheetType.Captions
                                ) {
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                        }
                    }
                },
                sheetShape = RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius),
            ) {
                Scaffold(
                    modifier = Modifier.navigationBarsPadding(),
                    topBar = {
                        if (uiState.isSceneLoaded) {
                            configuration.navigationBar?.let {
                                EditorComponent(
                                    modifier = Modifier.onSizeChanged {
                                        viewModel.send(Event.OnNavigationBarSizeChange(it.width / oneDpInPx, it.height / oneDpInPx))
                                    },
                                    component = it,
                                    onHide = {
                                        viewModel.send(Event.OnNavigationBarSizeChange(0F, 0F))
                                    },
                                )
                            }
                        }
                    },
                ) { paddingValues ->
                    contentPadding = paddingValues
                    var clipboardMenuOffset by remember { mutableStateOf<Offset?>(null) }
                    val clipboardFocusRequester = remember { FocusRequester() }
                    val clipboardEnabled = uiState.isSceneLoaded && !uiState.isEditingText
                    ClipboardFocus(clipboardEnabled, clipboardFocusRequester)
                    Box(
                        Modifier.clipboardShortcuts(
                            enabled = clipboardEnabled,
                            focusRequester = clipboardFocusRequester,
                            actionLabels = Triple(
                                stringResource(android.R.string.cut),
                                stringResource(android.R.string.copy),
                                stringResource(android.R.string.paste),
                            ),
                            onCopy = { viewModel.send(ClipboardEvent.Copy(it)) },
                            onPaste = { viewModel.send(ClipboardEvent.Paste) },
                        ),
                    ) {
                        val orientation = LocalConfiguration.current.orientation
                        val blocksCanvasAndTimelineInteraction =
                            bottomSheetContent?.type is SheetType.Voiceover &&
                                viewModel.isVoiceOverRecordingInProgress
                        EngineCanvasView(
                            renderTarget = renderTarget,
                            engine = viewModel.engine,
                            isCanvasVisible = uiState.isSceneLoaded,
                            passTouches = uiState.allowEditorInteraction && !blocksCanvasAndTimelineInteraction,
                            onMoveStart = { viewModel.send(Event.OnCanvasMove(true)) },
                            onMoveEnd = { viewModel.send(Event.OnCanvasMove(false)) },
                            onTouch = { viewModel.send(Event.OnCanvasTouch) },
                            onSizeChanged = { viewModel.send(Event.OnResetZoom) },
                            onLongPress = { if (clipboardEnabled) clipboardMenuOffset = it },
                            canDrop = { clipboardEnabled && viewModel.canDrop(it) },
                            onDrop = { viewModel.send(ClipboardEvent.Drop(it)) },
                            loadScene = {
                                isOverlayVisible = true
                                viewModel.send(
                                    Event.OnLoadScene(
                                        inPortraitMode = orientation != Configuration.ORIENTATION_LANDSCAPE,
                                    ),
                                )
                            },
                        )
                        ClipboardMenu(
                            offset = clipboardMenuOffset,
                            // Read when the menu opens, so the actions match the selection of the long press.
                            actions = remember(clipboardMenuOffset) {
                                if (clipboardMenuOffset == null) ClipboardActions.None else viewModel.clipboardActions()
                            },
                            onCopy = { viewModel.send(ClipboardEvent.Copy(it)) },
                            onPaste = { viewModel.send(ClipboardEvent.Paste) },
                            onDismiss = { clipboardMenuOffset = null },
                        )
                        if (pageTransition.image != null) {
                            Box(Modifier.fillMaxSize().background(canvasColor))
                        }
                        if (showsPanelAndDock && isSideBySide) {
                            Column(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    // The Scaffold content runs under the navigation bar.
                                    .padding(top = paddingValues.calculateTopPadding())
                                    .fillMaxHeight()
                                    .width(columnWidth)
                                    .background(colorScheme.surface)
                                    // The canvas runs under the column, so the column takes the touches where it is blank.
                                    .pointerInput(Unit) {},
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                configuration.bottomPanel?.let {
                                    EditorComponent(
                                        // Weighted, so that the dock is measured first and a tall timeline cannot push it out.
                                        modifier = Modifier.weight(1F, fill = false).onSizeChanged {
                                            viewModel.send(Event.OnBottomPanelSizeChange(it.width / oneDpInPx, it.height / oneDpInPx))
                                        },
                                        component = it,
                                        onHide = {
                                            viewModel.send(Event.OnBottomPanelSizeChange(0F, 0F))
                                        },
                                    )
                                }
                                configuration.dock?.let {
                                    EditorComponent(
                                        modifier = Modifier.onSizeChanged {
                                            viewModel.send(Event.OnDockSizeChange(it.width / oneDpInPx, it.height / oneDpInPx))
                                        },
                                        component = it,
                                        onHide = {
                                            viewModel.send(Event.OnDockSizeChange(0F, 0F))
                                        },
                                    )
                                }
                            }
                        } else if (showsPanelAndDock) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = uiState.bottomPanelMaxHeightInDp.dp)
                                    .align(Alignment.BottomStart),
                            ) {
                                configuration.bottomPanel?.let {
                                    EditorComponent(
                                        modifier = Modifier.onSizeChanged {
                                            viewModel.send(Event.OnBottomPanelSizeChange(it.width / oneDpInPx, it.height / oneDpInPx))
                                        },
                                        component = it,
                                        onHide = {
                                            viewModel.send(Event.OnBottomPanelSizeChange(0F, 0F))
                                        },
                                    )
                                }
                                configuration.dock?.let {
                                    EditorComponent(
                                        modifier = Modifier.onSizeChanged {
                                            viewModel.send(Event.OnDockSizeChange(it.width / oneDpInPx, it.height / oneDpInPx))
                                        },
                                        component = it,
                                        onHide = {
                                            viewModel.send(Event.OnDockSizeChange(0F, 0F))
                                        },
                                    )
                                }
                            }
                        }
                        if (uiState.isSceneLoaded) {
                            if (uiState.isEditingText && uiState.editingTextCardUiState != null) {
                                EditingTextCard(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .onGloballyPositioned {
                                            viewModel.send(Event.OnKeyboardHeightChange(it.size.height / oneDpInPx))
                                        },
                                    uiState = uiState.editingTextCardUiState,
                                    onEvent = onEvent,
                                )
                            }

                            configuration.canvasMenu?.let {
                                EditorComponent(component = it)
                            }

                            val inspectorBar = configuration.inspectorBar
                            inspectorBar?.let {
                                EditorComponent(
                                    modifier = if (isSideBySide) {
                                        // The bar's top corner beside the canvas is round, as the top corners of a sheet are.
                                        Modifier
                                            .align(Alignment.BottomEnd)
                                            .width(columnWidth)
                                            .clip(RoundedCornerShape(topStart = SheetCornerRadius))
                                    } else {
                                        Modifier.align(Alignment.BottomStart)
                                    }.onSizeChanged {
                                        viewModel.send(Event.OnInspectorBarSizeChange(it.width / oneDpInPx, it.height / oneDpInPx))
                                    },
                                    component = it,
                                    onHide = {
                                        viewModel.send(Event.OnInspectorBarSizeChange(0F, 0F))
                                    },
                                )
                            }
                            // The colors are keys, otherwise a mode change in place keeps the colors of the previous theme.
                            LaunchedEffect(
                                bottomSheetContent,
                                inspectorBar?.visible,
                                uiState.pagesState,
                                anyComposable,
                                surfaceColor,
                                sheetColor,
                                canvasColor,
                                libraryColor,
                            ) {
                                navigationBarColor = when {
                                    anyComposable != null -> sheetColor
                                    bottomSheetContent == null -> {
                                        when {
                                            uiState.pagesState != null -> libraryColor
                                            inspectorBar?.visible == true -> surfaceColor
                                            else -> canvasColor
                                        }
                                    }
                                    bottomSheetContent is LibraryTabsBottomSheetContent -> {
                                        libraryColor
                                    }
                                    else -> {
                                        sheetColor
                                    }
                                }
                            }

                            if (blocksCanvasAndTimelineInteraction) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    awaitPointerEvent().changes.forEach { change ->
                                                        change.consume()
                                                    }
                                                }
                                            }
                                        },
                                )
                            }
                        }
                    }
                }
                contentPadding?.let {
                    Box {
                        EditorPagesUi(
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(top = it.calculateTopPadding(), bottom = it.calculateBottomPadding() + 84.dp)
                                .fillMaxSize(),
                            state = pageTransition.heldPagesState ?: uiState.pagesState,
                            onEvent = onEvent,
                            transitionPage = pageTransition.page,
                            onPageBounds = pageTransition::onPageBounds,
                        )
                        EditorPagesDock(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .systemBarsPadding()
                                .height(84.dp),
                            state = uiState.pagesState,
                            onEvent = onEvent,
                        )
                    }
                }
            }
        }
        PageOverviewTransitionOverlay(pageTransition)
        SystemNavBar(navigationBarColor)
        // Side by side, a sheet and the inspector bar cover only the column, so the strip under the canvas keeps the
        // canvas colour. The page overview covers the whole editor, and no column shows before the scene loads.
        val coloursOnlyTheColumn = isSideBySide && uiState.isSceneLoaded && uiState.pagesState == null
        Surface(
            color = if (coloursOnlyTheColumn) canvasColor else navigationBarColor,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(navigationBarHeight),
        ) {}
        if (coloursOnlyTheColumn) {
            Surface(
                color = navigationBarColor,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .width(columnWidth)
                    .height(navigationBarHeight),
            ) {}
        }
        SnackbarHost(
            hostState = snackBarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(12.dp),
            snackbar = { snackbarData ->
                Snackbar(
                    action = {
                        IconButton(onClick = { snackbarData.dismiss() }) {
                            Icon(IconPack.Close, contentDescription = null)
                        }
                    },
                    actionOnNewLine = false,
                    content = { Text(snackbarData.visuals.message) },
                )
            },
        )

        if (isOverlayVisible) {
            configuration.overlay?.let {
                EditorComponent(component = it)
            }
        }

        if (showCameraPermissionsView) {
            Column(
                modifier = Modifier
                    .systemBarsPadding()
                    .background(canvasColor)
                    .fillMaxSize()
                    .align(Alignment.TopCenter)
                    .requiredWidth(264.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PermissionsView(
                    requestOnlyCameraPermission = true,
                    onAllPermissionsGranted = {
                        showCameraPermissionsView = false
                        launchContract()
                    },
                    onClose = {
                        showCameraPermissionsView = false
                    },
                )
            }
            BackHandler(showCameraPermissionsView) {
                showCameraPermissionsView = false
            }
        }
    }
}
