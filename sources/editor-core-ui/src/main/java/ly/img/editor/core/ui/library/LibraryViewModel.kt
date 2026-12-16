package ly.img.editor.core.ui.library

import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ly.img.camera.core.Capture
import ly.img.editor.core.EditorContext
import ly.img.editor.core.EditorScope
import ly.img.editor.core.currentLanguageCode
import ly.img.editor.core.library.AssetType
import ly.img.editor.core.library.LibraryCategory
import ly.img.editor.core.library.LibraryContent
import ly.img.editor.core.library.data.AssetSourceType
import ly.img.editor.core.library.data.SystemGalleryAssetSourceType
import ly.img.editor.core.library.data.SystemGalleryPermission
import ly.img.editor.core.library.data.TypefaceProvider
import ly.img.editor.core.library.data.UploadAssetSourceType
import ly.img.editor.core.ui.Environment
import ly.img.editor.core.ui.EventsHandler
import ly.img.editor.core.ui.engine.ROLE_ADOPTER
import ly.img.editor.core.ui.engine.Scope
import ly.img.editor.core.ui.engine.awaitEngineAndSceneLoad
import ly.img.editor.core.ui.engine.dpToCanvasUnit
import ly.img.editor.core.ui.engine.getCamera
import ly.img.editor.core.ui.engine.getCurrentPage
import ly.img.editor.core.ui.engine.getSafeBackgroundTrack
import ly.img.editor.core.ui.engine.overrideAndRestore
import ly.img.editor.core.ui.library.components.section.LibrarySectionItem
import ly.img.editor.core.ui.library.data.font.FontDataMapper
import ly.img.editor.core.ui.library.data.font.TypefaceUpload
import ly.img.editor.core.ui.library.engine.isVideoBlock
import ly.img.editor.core.ui.library.state.AssetLibraryUiState
import ly.img.editor.core.ui.library.state.AssetsData
import ly.img.editor.core.ui.library.state.AssetsLoadState
import ly.img.editor.core.ui.library.state.CategoryLoadState
import ly.img.editor.core.ui.library.state.LibraryCategoryStackData
import ly.img.editor.core.ui.library.state.WrappedAsset
import ly.img.editor.core.ui.library.util.AssetLibraryUiConfig
import ly.img.editor.core.ui.library.util.LibraryEvent
import ly.img.editor.core.ui.library.util.LibraryEvent.OnAddAsset
import ly.img.editor.core.ui.library.util.LibraryEvent.OnAddCameraCaptures
import ly.img.editor.core.ui.library.util.LibraryEvent.OnAddCameraRecordings
import ly.img.editor.core.ui.library.util.LibraryEvent.OnAddUri
import ly.img.editor.core.ui.library.util.LibraryEvent.OnAssetLongClick
import ly.img.editor.core.ui.library.util.LibraryEvent.OnDispose
import ly.img.editor.core.ui.library.util.LibraryEvent.OnDrillDown
import ly.img.editor.core.ui.library.util.LibraryEvent.OnEnterSearchMode
import ly.img.editor.core.ui.library.util.LibraryEvent.OnFetch
import ly.img.editor.core.ui.library.util.LibraryEvent.OnPopStack
import ly.img.editor.core.ui.library.util.LibraryEvent.OnReplaceAsset
import ly.img.editor.core.ui.library.util.LibraryEvent.OnReplaceUri
import ly.img.editor.core.ui.library.util.LibraryEvent.OnSearchTextChange
import ly.img.editor.core.ui.library.util.LibraryUiEvent
import ly.img.editor.core.ui.library.util.resolveGroupTitle
import ly.img.editor.core.ui.register
import ly.img.engine.Asset
import ly.img.engine.AssetDefinition
import ly.img.engine.AssetPlacement
import ly.img.engine.ContentFillMode
import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockType
import ly.img.engine.Engine
import ly.img.engine.EngineErrorCode
import ly.img.engine.EngineException
import ly.img.engine.FillType
import ly.img.engine.FindAssetsQuery
import ly.img.engine.FindAssetsResult
import ly.img.engine.PositionMode
import ly.img.engine.ShapeType
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.Stack
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.DurationUnit

@Stable
class LibraryViewModel(
    private val editorScope: EditorScope,
) : ViewModel() {
    private val imageLoader = Environment.getImageLoader()
    private val editor: EditorContext
        get() = editorScope.run { editorContext }
    private val engine: Engine
        get() = editor.engine

    private val typefaceProvider = TypefaceProvider()
    private val fontDataMapper = FontDataMapper()
    private val typefaceUploads = Mutex()

    private val _uiEvent = Channel<LibraryUiEvent>()
    val uiEvent = _uiEvent.receiveAsFlow()

    // Durable, editor-scoped surface for asset-apply failures. Unlike [uiEvent] (a rendezvous
    // channel consumed only while the library sheet is composed), this is collected at the
    // editor level so the error still reaches the user after the sheet dismisses. Buffered so
    // emission never suspends the apply coroutine.
    private val _assetApplyError = MutableSharedFlow<Throwable>(extraBufferCapacity = 1)
    val assetApplyError: SharedFlow<Throwable> = _assetApplyError

    val assetLibrary
        get() = editor.configuration.value?.assetLibrary

    val navBarItems
        get() = assetLibrary?.tabs?.invoke() ?: emptyList()

    private val libraryStackDataMapping by lazy {
        hashMapOf<LibraryCategory, LibraryCategoryStackData>()
    }

    init {
        viewModelScope.launch {
            engine.awaitStart()
            engine.asset.onAssetSourceUpdated().collect(::onAssetSourceUpdated)
        }
    }

    private val eventHandler = EventsHandler(coroutineScope = viewModelScope) {
        register<OnDispose> {
            onDispose(it.libraryCategories)
        }
        register<OnDrillDown> {
            onDrillDown(it.libraryCategory, it.expandContent)
        }
        register<OnEnterSearchMode> {
            onEnterSearchMode(it.enter, it.libraryCategory)
        }
        register<OnFetch> {
            getLibraryCategoryData(it.libraryCategory).isActive = true
            onFetch(it.libraryCategory, it.reset)
        }
        register<OnPopStack> {
            onPopStack(it.libraryCategory)
        }
        register<OnSearchTextChange> {
            onSearchTextChange(it.value, it.libraryCategory, it.debounce)
        }
        register<OnReplaceAsset> {
            onReplaceAsset(it.wrappedAsset.assetSourceType, it.wrappedAsset.asset, it.designBlock, it.wrappedAsset.assetType)
        }
        register<OnReplaceUri> {
            onReplaceUri(it.assetSource, it.uri, it.designBlock)
        }
        register<OnAddAsset> {
            onAddAsset(it.wrappedAsset.assetSourceType, it.wrappedAsset.asset, it.addToBackgroundTrack)
        }
        register<OnAddUri> {
            onAddUri(it.assetSource, it.uri, it.addToBackgroundTrack)
        }
        register<LibraryEvent.OnUploadTypefaces> {
            onUploadTypefaces(it.uris)
        }
        register<OnAddCameraRecordings> {
            onAddCameraRecordings(it.assetSource, it.recordings)
        }
        register<OnAddCameraCaptures> {
            onAddCameraCaptures(it.photoAssetSource, it.videoAssetSource, it.captures, it.appendToBackgroundTrack)
        }
        register<OnAssetLongClick> {
            onAssetLongClick(it.wrappedAsset)
        }
    }

    fun onEvent(event: LibraryEvent) = eventHandler.handleEvent(event)

    fun getAssetLibraryUiState(libraryCategory: LibraryCategory): StateFlow<AssetLibraryUiState> =
        getLibraryCategoryData(libraryCategory).uiStateFlow

    private fun getLibraryCategoryData(libraryCategory: LibraryCategory): LibraryCategoryStackData =
        libraryStackDataMapping.getOrPut(libraryCategory) {
            LibraryCategoryStackData(
                uiStateFlow = MutableStateFlow(
                    AssetLibraryUiState(
                        libraryCategory = libraryCategory,
                        titleRes = libraryCategory.tabTitleRes,
                        isSearchEnabled = supportsSearch(libraryCategory.content),
                    ),
                ),
                dataStack = Stack<LibraryContent>().apply { push(libraryCategory.content) },
            )
        }

    private fun onAssetLongClick(wrappedAsset: WrappedAsset) {
        val assetSourceType = wrappedAsset.assetSourceType
        val asset = wrappedAsset.asset
        val sourceId = assetSourceType.sourceId
        val assetLicense = asset.license
        val sourceLicense = engine.asset.getLicense(sourceId)
        val showAssetDetails = assetLicense != null || sourceLicense != null
        if (!showAssetDetails) return
        val assetCredits = asset.credits
        val sourceCredits = engine.asset.getCredits(sourceId)
        viewModelScope.launch {
            _uiEvent.send(
                LibraryUiEvent.ShowAssetCredits(
                    assetLabel = asset.label ?: asset.getMeta("filename") ?: asset.id,
                    assetCredits = assetCredits,
                    assetLicense = assetLicense,
                    assetSourceCredits = sourceCredits,
                    assetSourceLicense = sourceLicense,
                ),
            )
        }
    }

    private fun onAddAsset(
        assetSourceType: AssetSourceType,
        asset: Asset,
        addToBackgroundTrack: Boolean,
    ) {
        viewModelScope.launch {
            engine.awaitEngineAndSceneLoad()
            val isSystemGallerySelection = assetSourceType is SystemGalleryAssetSourceType
            Log.d(
                TAG,
                "onAddAsset start source=${assetSourceType.sourceId} isSystemGallery=$isSystemGallerySelection meta=${asset.meta}",
            )

            var resolvedAssetSourceType = assetSourceType
            var resolvedAsset = asset
            val isTextDesign = asset.isTextDesign(assetSourceType)
            val applyResult = runCatching {
                val placement = if (isTextDesign) {
                    AssetPlacement(parent = engine.getCurrentPage())
                } else {
                    AssetPlacement()
                }
                engine.asset.applyAssetSourceAsset(resolvedAssetSourceType.sourceId, resolvedAsset, placement)
            }.onFailure {
                Log.w(
                    TAG,
                    "applyAssetSourceAsset failed for source=${resolvedAssetSourceType.sourceId} assetId=${resolvedAsset.id}",
                    it,
                )
            }
            var designBlock = applyResult.getOrNull()

            if (designBlock == null && isSystemGallerySelection) {
                Log.w(
                    TAG,
                    "applyAssetSourceAsset returned null for gallery assetId=${resolvedAsset.id}; attempting fallback",
                )
                val fallback = applySystemGalleryGalleryAsset(resolvedAsset)
                if (fallback != null) {
                    resolvedAssetSourceType = fallback.first
                    resolvedAsset = fallback.second
                    designBlock = fallback.third
                } else {
                    Log.e(TAG, "fallbackApplyGalleryAsset failed for assetId=${resolvedAsset.id}; aborting add")
                }
            }

            val finalDesignBlock = designBlock ?: run {
                applyResult.exceptionOrNull()?.let { _assetApplyError.tryEmit(it) }
                return@launch
            }

            runCatching { engine.asset.assetSourceContentsChanged(resolvedAssetSourceType.sourceId) }
            if (isSystemGallerySelection) {
                runCatching { engine.asset.assetSourceContentsChanged(AssetSourceType.GalleryAllVisuals.sourceId) }
            }

            placeDesignBlock(
                asset = resolvedAsset,
                isTextDesign = isTextDesign,
                designBlock = finalDesignBlock,
                inBackgroundTrack = addToBackgroundTrack,
            )
        }
    }

    private fun onAddUri(
        assetSourceType: UploadAssetSourceType,
        uri: Uri,
        addToBackgroundTrack: Boolean,
    ) {
        viewModelScope.launch {
            engine.awaitEngineAndSceneLoad()
            Log.d(TAG, "onAddUri source=${assetSourceType.sourceId} uri=$uri")
            val asset = uploadToAssetSource(assetSourceType, uri) ?: return@launch
            onAddAsset(assetSourceType, asset, addToBackgroundTrack)
            runCatching { SystemGalleryPermission.addSelected(uri, editor.activity) }
            // Also trigger refresh for gallery source if relevant
            runCatching {
                if (assetSourceType == AssetSourceType.ImageUploads || assetSourceType == AssetSourceType.VideoUploads) {
                    engine.asset.assetSourceContentsChanged(AssetSourceType.GalleryAllVisuals.sourceId)
                }
            }
        }
    }

    private fun onAddCameraRecordings(
        assetSource: UploadAssetSourceType,
        recordings: List<Pair<Uri, Duration>>,
    ) {
        viewModelScope.launch {
            engine.awaitEngineAndSceneLoad()
            val page = engine.getCurrentPage()
            val backgroundTrack = engine.getSafeBackgroundTrack()

            // set playhead position to end of background track
            engine.block.setPlaybackTime(page, engine.block.getDuration(backgroundTrack))

            recordings.forEach { (uri, duration) ->
                if (uploadToAssetSource(assetSource, uri, duration) == null) return@forEach
                // We cannot use engine.asset.applyAssetSourceAsset() here as it adds an undo step at the end.
                // We only want to add one undo step at the end after adding all the recordings.
                addCameraRecording(uri, duration)
            }

            engine.editor.addUndoStep()
        }
    }

    private suspend fun addCameraRecording(
        uri: Uri,
        duration: Duration,
    ) {
        val backgroundTrack = engine.getSafeBackgroundTrack()
        val id = engine.block.create(DesignBlockType.Graphic)
        val rectShape = engine.block.createShape(ShapeType.Rect)
        engine.block.setShape(id, rectShape)
        engine.block.appendChild(parent = backgroundTrack, child = id)
        engine.block.fillParent(id)

        val durationInDouble = duration.toDouble(DurationUnit.SECONDS)
        engine.block.setDuration(id, durationInDouble)
        val fill = engine.block.createFill(FillType.Video)
        engine.block.setString(fill, "fill/video/fileURI", uri.toString())
        engine.block.setFill(id, fill)

        // Refreshing the duration helps to resolve rounding errors (in case the duration set is slightly off from the actual duration)
        refreshDuration(
            designBlock = id,
            fill = fill,
            resolvedClipDuration = durationInDouble,
            inBackgroundTrack = true,
        )
    }

    private fun onAddCameraCaptures(
        photoAssetSource: UploadAssetSourceType,
        videoAssetSource: UploadAssetSourceType,
        captures: List<Capture>,
        appendToBackgroundTrack: Boolean,
    ) {
        viewModelScope.launch {
            engine.awaitEngineAndSceneLoad()

            if (appendToBackgroundTrack) {
                val page = engine.getCurrentPage()
                val backgroundTrack = engine.getSafeBackgroundTrack()

                // set playhead position to end of background track
                engine.block.setPlaybackTime(page, engine.block.getDuration(backgroundTrack))

                captures.forEach { capture ->
                    when (capture) {
                        is Capture.Photo -> {
                            uploadToAssetSource(photoAssetSource, capture.uri)
                            addCameraPhoto(capture.uri, capture.clipDuration)
                        }
                        is Capture.Video -> {
                            val videoUri = capture.recording.videos.first().uri
                            val videoDuration = capture.recording.duration
                            uploadToAssetSource(videoAssetSource, videoUri, videoDuration)
                            addCameraRecording(videoUri, videoDuration)
                        }
                    }
                }

                engine.editor.addUndoStep()
            } else {
                // Non-timeline scenes (design / photo / apparel / postcard): place each capture on the current
                // page centered, just like the gallery picker does for added images.
                captures.forEach { capture ->
                    when (capture) {
                        is Capture.Photo -> {
                            val asset = uploadToAssetSource(photoAssetSource, capture.uri) ?: return@forEach
                            onAddAsset(photoAssetSource, asset, addToBackgroundTrack = false)
                        }
                        is Capture.Video -> {
                            val videoUri = capture.recording.videos.first().uri
                            val videoDuration = capture.recording.duration
                            val asset = uploadToAssetSource(videoAssetSource, videoUri, videoDuration) ?: return@forEach
                            onAddAsset(videoAssetSource, asset, addToBackgroundTrack = false)
                        }
                    }
                }
            }
        }
    }

    private fun addCameraPhoto(
        uri: Uri,
        duration: Duration,
    ) {
        val backgroundTrack = engine.getSafeBackgroundTrack()
        val id = engine.block.create(DesignBlockType.Graphic)
        val rectShape = engine.block.createShape(ShapeType.Rect)
        engine.block.setShape(id, rectShape)
        engine.block.appendChild(parent = backgroundTrack, child = id)
        engine.block.fillParent(id)

        val durationInDouble = duration.toDouble(DurationUnit.SECONDS)
        engine.block.setDuration(id, durationInDouble)
        val fill = engine.block.createFill(FillType.Image)
        engine.block.setString(fill, "fill/image/imageFileURI", uri.toString())
        engine.block.setFill(id, fill)
    }

    private fun onReplaceAsset(
        assetSourceType: AssetSourceType,
        asset: Asset,
        designBlock: DesignBlock,
        assetType: AssetType = AssetType.Image,
    ) {
        val isTextDesign = asset.isTextDesign(assetSourceType)
        viewModelScope.launch {
            engine.awaitEngineAndSceneLoad()
            // Text Designs restyle the same text block without changing its kind or fill playback.
            if (!isTextDesign) {
                // TODO: Setting asset kind and looping should be handled by the engine
                if (engine.block.supportsFill(designBlock)) {
                    val fill = engine.block.getFill(designBlock)
                    if (fill != null && engine.block.supportsPlaybackControl(fill)) {
                        engine.block.setLooping(fill, looping = asset.getMeta("looping").toBoolean())
                    }
                }
                val defaultKind = DesignBlockType.get(engine.block.getType(designBlock)).key
                val currentKind = runCatching { engine.block.getKind(designBlock) }.getOrDefault(defaultKind)
                val replacementKind = asset.getMeta("kind") ?: currentKind.takeUnless { it == VOICEOVER_KIND } ?: defaultKind
                engine.block.setKind(designBlock, kind = replacementKind)
            }
            try {
                if (isTextDesign) {
                    if (!engine.block.isValid(designBlock)) return@launch
                    engine.asset.applyAssetSourceAsset(assetSourceType.sourceId, asset, designBlock)
                    engine.editor.addUndoStep()
                    return@launch
                }
                engine.asset.applyAssetSourceAsset(assetSourceType.sourceId, asset, designBlock)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                if (!isTextDesign) throw exception
                if ((exception as? EngineException)?.code != EngineErrorCode.ASYNC_OPERATION_CANCELLED) {
                    _assetApplyError.tryEmit(exception)
                }
                return@launch
            }
            if (assetType == AssetType.Sticker) {
                engine.overrideAndRestore(designBlock, Scope.LayerCrop) {
                    engine.block.setContentFillMode(designBlock, ContentFillMode.CONTAIN)
                }
            }

            setBlockName(asset, designBlock)

            if (engine.editor.getRole() == ROLE_ADOPTER) {
                engine.block.setPlaceholderEnabled(designBlock, false)
            }

            if (engine.block.isVideoBlock(designBlock) ||
                DesignBlockType.get(engine.block.getType(designBlock)) == DesignBlockType.Audio
            ) {
                val oldDuration = engine.block.getDuration(designBlock)
                asset.getDuration()?.let { duration ->
                    engine.block.setDuration(designBlock, min(duration, oldDuration))
                }
                val fillBlock = if (engine.block.supportsFill(designBlock)) {
                    checkNotNull(engine.block.getFill(designBlock))
                } else {
                    designBlock
                }

                refreshDuration(designBlock, fillBlock, oldDuration)

                if (engine.block.supportsTrim(fillBlock)) {
                    runCatching {
                        // need to ensure that the resource has been loaded before setting trim properties
                        engine.block.forceLoadAVResource(fillBlock)
                        engine.block.setTrimOffset(fillBlock, 0.0)
                        engine.block.setTrimLength(fillBlock, engine.block.getDuration(designBlock))
                    }
                }
            }
        }
        if (!isTextDesign) engine.editor.addUndoStep()
    }

    /** Registers [AssetSourceType.TypefaceUploads] when the host has not, so the font list can always take uploads. */
    suspend fun ensureTypefaceUploadSource() {
        engine.awaitEngineAndSceneLoad()
        val sourceId = AssetSourceType.TypefaceUploads.sourceId
        if (sourceId !in engine.asset.findAllSources()) {
            engine.asset.addLocalSource(sourceId = sourceId, supportedMimeTypes = TypefaceUpload.mimeTypes)
        }
    }

    private fun onUploadTypefaces(uris: List<Uri>) {
        viewModelScope.launch {
            ensureTypefaceUploadSource()
            val source = AssetSourceType.TypefaceUploads
            uris.forEach { uri ->
                try {
                    uploadTypeface(source, uri)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _assetApplyError.tryEmit(exception)
                }
            }
        }
    }

    // Faces of one family merge into one asset, so a second upload must read the asset that the first one added.
    private suspend fun uploadTypeface(
        source: UploadAssetSourceType,
        uri: Uri,
    ) = typefaceUploads.withLock {
        val meta = buildMap {
            put("uri", uri.toString())
            resolveMimeType(uri, source)?.let { put("mimeType", it) }
        }
        val onUpload = requireNotNull(editor.configuration.value?.onUpload)
        val uploaded = onUpload.invoke(editorScope, AssetDefinition(id = UUID.randomUUID().toString(), meta = meta), source)
        val uploadedUri = Uri.parse(requireNotNull(uploaded.meta?.get("uri")) { "The uploaded font has no uri." })
        val info = engine.editor.getFontInfo(uploadedUri.toString())
        val id = TypefaceUpload.assetId(info.family)
        val existing = engine.asset.fetchAsset(source.sourceId, id)
        val typeface = TypefaceUpload.merge(uploaded, uploadedUri, info, existing?.payload?.typeface)
        // A source keeps one asset per id. Remove the family only now, otherwise a failed upload loses its faces.
        if (existing != null) engine.asset.removeAsset(source.sourceId, id)
        engine.asset.addAsset(sourceId = source.sourceId, asset = typeface)
    }

    private fun onReplaceUri(
        assetSource: UploadAssetSourceType,
        uri: Uri,
        designBlock: DesignBlock,
    ) {
        viewModelScope.launch {
            engine.awaitEngineAndSceneLoad()
            val asset = uploadToAssetSource(assetSource, uri) ?: return@launch
            onReplaceAsset(assetSource, asset, designBlock)
        }
    }

    private suspend fun placeDesignBlock(
        asset: Asset,
        isTextDesign: Boolean,
        designBlock: DesignBlock,
        inBackgroundTrack: Boolean,
    ) {
        setBlockName(asset, designBlock)

        val page = engine.getCurrentPage()
        // The layout can finish after a page switch. Keep the engine's original placement in that case.
        if (isTextDesign && engine.block.getParent(designBlock) != page) return

        if (inBackgroundTrack) {
            val backgroundTrack = engine.getSafeBackgroundTrack()
            engine.block.appendChild(parent = backgroundTrack, child = designBlock)
            engine.block.fillParent(designBlock)
            engine.block.setPlaybackTime(page, engine.block.getTimeOffset(designBlock))
        } else {
            engine.block.appendChild(parent = page, child = designBlock)

            // Adjust the time offset
            val minClipDuration = 1.0
            val playbackTime = engine.block.getPlaybackTime(page)
            val totalDuration = engine.block.getDuration(page)

            // Prevent inserting at the very end of the timeline, always insert audio at the beginning
            val clampedOffset = if (DesignBlockType.get(engine.block.getType(designBlock)) == DesignBlockType.Audio) {
                0.0
            } else {
                max(0.0, min(playbackTime, totalDuration - minClipDuration))
            }

            engine.block.setTimeOffset(designBlock, offset = clampedOffset)
            placeDesignBlock(designBlock)
        }

        asset.getDuration()?.let { duration ->
            engine.block.setDuration(designBlock, duration)
        }

        val fillBlock = if (DesignBlockType.get(engine.block.getType(designBlock)) == DesignBlockType.Audio) {
            // Prevent audio blocks from being considered in the z-index reordering
            engine.block.setAlwaysOnTop(designBlock, true)
            designBlock
        } else if (engine.block.isVideoBlock(designBlock)) {
            engine.block.getFill(designBlock)
        } else {
            null
        }

        fillBlock?.let { fill ->
            runCatching {
                engine.block.forceLoadAVResource(fill)
                if (fill == designBlock && asset.getDuration() == null) {
                    engine.block.setDuration(
                        designBlock,
                        min(engine.block.getDuration(designBlock), engine.block.getAVResourceTotalDuration(fill)),
                    )
                }
            }
        }
    }

    private suspend fun refreshDuration(
        designBlock: DesignBlock,
        fill: DesignBlock,
        resolvedClipDuration: Double,
        inBackgroundTrack: Boolean = false,
    ) {
        runCatching {
            engine.block.forceLoadAVResource(fill)
            val totalDuration = engine.block.getAVResourceTotalDuration(fill)
            val resolvedDuration = if (inBackgroundTrack) totalDuration else min(resolvedClipDuration, totalDuration)
            engine.block.setDuration(designBlock, resolvedDuration)
        }
    }

    private fun setBlockName(
        asset: Asset,
        designBlock: DesignBlock,
    ) {
        asset.label?.let { label ->
            engine.block.setMetadata(designBlock, "name", label)
        }
    }

    private fun placeDesignBlock(designBlock: DesignBlock) {
        val page = engine.getCurrentPage()
        val camera = engine.getCamera()
        val width = engine.block.getFrameWidth(designBlock)
        val height = engine.block.getFrameHeight(designBlock)

        val pixelRatio = engine.block.getFloat(camera, "camera/pixelRatio")
        val cameraWidth = engine.block.getFloat(camera, "camera/resolution/width") / pixelRatio
        val cameraHeight = engine.block.getFloat(camera, "camera/resolution/height") / pixelRatio

        val screenRect = RectF(0f, 0f, cameraWidth, cameraHeight)
        val pageRect = engine.block.getScreenSpaceBoundingBoxRect(listOf(page))
        val pageWidth = pageRect.width()

        // find visible page rect
        val visiblePageRect = RectF()
        visiblePageRect.setIntersect(pageRect, screenRect)

        // set the position of the new block in the center of the visible page
        engine.block.setPositionXMode(designBlock, PositionMode.ABSOLUTE)
        engine.block.setPositionYMode(designBlock, PositionMode.ABSOLUTE)

        val newX = engine.dpToCanvasUnit((visiblePageRect.left - pageRect.left) + visiblePageRect.width() / 2) - width / 2
        val newY = engine.dpToCanvasUnit((visiblePageRect.top - pageRect.top) + visiblePageRect.height() / 2) - height / 2

        engine.block.setPositionX(designBlock, newX)
        engine.block.setPositionY(designBlock, newY)

        // scale down the new block
        if (pageWidth > cameraWidth) {
            engine.block.scale(designBlock, cameraWidth / pageWidth, 0.5f, 0.5f)
        }

        // Shift by up to 8 % of the visible page, as the engine's default placement does, otherwise successive adds stack.
        val offsetX = randomOffset(engine.dpToCanvasUnit(visiblePageRect.width()), engine.block.getFrameWidth(designBlock))
        val offsetY = randomOffset(engine.dpToCanvasUnit(visiblePageRect.height()), engine.block.getFrameHeight(designBlock))
        engine.block.setPositionX(designBlock, engine.block.getPositionX(designBlock) + offsetX)
        engine.block.setPositionY(designBlock, engine.block.getPositionY(designBlock) + offsetY)
    }

    // The limit keeps the block inside the visible page, so a block as large as it stays centred.
    private fun randomOffset(
        visibleSize: Float,
        blockSize: Float,
    ): Float {
        val limit = min(MAX_PLACEMENT_OFFSET * visibleSize, (visibleSize - blockSize) / 2)
        return if (limit > 0f) Random.nextDouble(-limit.toDouble(), limit.toDouble()).toFloat() else 0f
    }

    private fun onDispose(libraryCategories: List<LibraryCategory>) {
        libraryCategories.forEach {
            getLibraryCategoryData(it).isActive = false
            // clear search
            onSearchTextChange("", it, debounce = false, force = true)
            // get out of search mode
            onEnterSearchMode(enter = false, it)
            // go to root
            val categoryData = getLibraryCategoryData(it)
            val dataStack = categoryData.dataStack
            dataStack.subList(1, dataStack.size).clear()
        }
    }

    private fun onEnterSearchMode(
        enter: Boolean,
        libraryCategory: LibraryCategory,
    ) {
        val categoryData = getLibraryCategoryData(libraryCategory)
        val uiStateFlow = categoryData.uiStateFlow
        if (!uiStateFlow.value.isSearchEnabled) return
        if (enter == uiStateFlow.value.isInSearchMode) return
        uiStateFlow.update { it.copy(isInSearchMode = enter) }
    }

    private fun onSearchTextChange(
        value: String,
        libraryCategory: LibraryCategory,
        debounce: Boolean,
        force: Boolean = false,
    ) {
        val categoryData = getLibraryCategoryData(libraryCategory)
        if (!force && !categoryData.uiStateFlow.value.isSearchEnabled) return
        val oldValue = categoryData.uiStateFlow.value.searchText
        if (!force && oldValue == value) return

        categoryData.uiStateFlow.update { it.copy(searchText = value) }

        // cancel previous search job
        categoryData.searchJob?.cancel()

        viewModelScope.launch {
            // debounce is only needed when user is typing
            if (debounce) {
                delay(500)
            }

            // cancel previous fetch job
            categoryData.fetchJob?.cancel()
            categoryData.dirty = true

            categoryData.uiStateFlow.update {
                it.copy(
                    isRoot = if (force) true else it.isRoot,
                    titleRes = if (force) libraryCategory.tabTitleRes else it.titleRes,
                    title = if (force) null else it.title,
                    assetsData = AssetsData(),
                    sectionItems = if (force) listOf() else it.sectionItems,
                )
            }

            // we only need to fetch when user is searching
            if (!force) {
                onFetch(libraryCategory)
            }
        }.also {
            categoryData.searchJob
        }
    }

    private fun onFetch(
        libraryCategory: LibraryCategory,
        reset: Boolean = true,
    ) {
        val categoryData = getLibraryCategoryData(libraryCategory)
        val currentAssets = categoryData.uiStateFlow.value.assetsData
        Log.d(
            "LibraryViewModel",
            "onFetch(category=${libraryCategory.tabTitleRes}, reset=$reset, dirty=${categoryData.dirty}, page=${currentAssets.page}, assets=${currentAssets.assets.size})",
        )
        val content = categoryData.dataStack.last()
        val searchEnabled = supportsSearch(content)

        if (!reset && !categoryData.dirty) {
            categoryData.fetchJob?.cancel()
            categoryData.fetchJob = when (content) {
                is LibraryContent.Sections -> loadContent(categoryData, content)
                is LibraryContent.Grid -> loadContent(categoryData, content)
            }
            if (!categoryData.uiStateFlow.value.isSearchEnabled && searchEnabled) {
                categoryData.uiStateFlow.update { it.copy(isSearchEnabled = true) }
            }
            Log.d(
                "LibraryViewModel",
                "onFetch paginate category=${libraryCategory.tabTitleRes} nextPage=${currentAssets.page}",
            )
            return
        }

        if (content is LibraryContent.Sections && AssetLibraryUiConfig.autoExpandSingleSection) {
            val singleSection = content.sections.singleOrNull()
            // Do not auto-expand sections that produce per-group sub-sections via
            // addGroupedSubSections or groupTitleKeyPrefix: those sections must render as grouped
            // sheets, not as a flat grid.
            val expandedContent = if (singleSection?.addGroupedSubSections != true &&
                singleSection?.groupTitleKeyPrefix == null
            ) {
                singleSection?.expandContent
            } else {
                null
            }
            if (expandedContent != null) {
                modifyDataStack(libraryCategory) { stack ->
                    stack.pop()
                    stack.push(expandedContent)
                }
                return
            }
        }

        // Mark as dirty to force reload after permission changes or stack mutations
        categoryData.dirty = true
        categoryData.fetchJob?.cancel()

        categoryData.uiStateFlow.update {
            it.copy(
                loadState = CategoryLoadState.Idle,
                assetsData = AssetsData(),
                sectionItems = listOf(),
                searchText = if (searchEnabled) it.searchText else "",
                isInSearchMode = if (searchEnabled) it.isInSearchMode else false,
                isRoot = true,
                titleRes = libraryCategory.tabTitleRes,
                title = null,
                isSearchEnabled = searchEnabled,
            )
        }

        categoryData.fetchJob = when (content) {
            is LibraryContent.Sections -> loadContent(categoryData, content)
            is LibraryContent.Grid -> loadContent(categoryData, content)
        }
    }

    private fun onAssetSourceUpdated(sourceId: String) {
        libraryStackDataMapping.forEach { (category, data) ->
            if (data.isActive && data.dataStack.last().referencesAssetSource(sourceId)) {
                refreshVisibleContent(category)
            }
        }
    }

    private fun refreshVisibleContent(libraryCategory: LibraryCategory) {
        val categoryData = libraryStackDataMapping[libraryCategory] ?: return
        val content = categoryData.dataStack.last()

        categoryData.fetchJob?.cancel()
        categoryData.dirty = true
        categoryData.uiStateFlow.update { state ->
            when (content) {
                is LibraryContent.Grid -> state.copy(
                    loadState = CategoryLoadState.Idle,
                    assetsData = AssetsData(),
                )
                is LibraryContent.Sections -> state.copy(
                    loadState = CategoryLoadState.Idle,
                    sectionItems = emptyList(),
                )
            }
        }

        categoryData.fetchJob = when (content) {
            is LibraryContent.Grid -> loadContent(categoryData, content)
            is LibraryContent.Sections -> loadContent(categoryData, content)
        }
    }

    private fun loadContent(
        categoryData: LibraryCategoryStackData,
        content: LibraryContent.Grid,
    ) = viewModelScope.launch {
        val uiStateFlow = categoryData.uiStateFlow
        val assetsData = uiStateFlow.value.assetsData
        Log.d(
            "LibraryViewModel",
            "loadContent(grid) page=${assetsData.page} assets=${assetsData.assets.size} canPaginate=${assetsData.canPaginate} state=${assetsData.assetsLoadState}",
        )
        val canLoadMore = (assetsData.page == 0 && assetsData.assets.isEmpty()) || assetsData.canPaginate
        val isLoading = assetsData.assetsLoadState == AssetsLoadState.Loading || assetsData.assetsLoadState == AssetsLoadState.Paginating
        if (canLoadMore.not() || isLoading) return@launch
        categoryData.dirty = false
        uiStateFlow.update {
            val searchEnabled = supportsSearch(content)
            var state = it.copy(
                titleRes = content.titleRes,
                title = content.title,
                isRoot = categoryData.dataStack.size == 1,
                assetsData = it.assetsData.copy(
                    assetType = content.assetType,
                    assetSourceType = content.sourceType,
                    assetsLoadState = if (assetsData.page == 0) AssetsLoadState.Loading else AssetsLoadState.Paginating,
                ),
                loadState = CategoryLoadState.LoadingAssets,
                isSearchEnabled = searchEnabled,
            )
            if (!searchEnabled) {
                state = state.copy(searchText = "", isInSearchMode = false)
            }
            state
        }
        val searchQuery = uiStateFlow.value.searchText
        runCatching {
            val findAssetsResult = findAssets(
                sourceId = content.sourceType.sourceId,
                query = searchQuery,
                groups = content.groups,
                page = assetsData.page,
                perPage = content.perPage,
            )
            Log.d(
                "LibraryViewModel",
                "loadContent(grid) fetched page=${assetsData.page} results=${findAssetsResult.assets.size} nextPage=${findAssetsResult.nextPage}",
            )
            val canPaginate = findAssetsResult.nextPage > 0
            val resultAssets = findAssetsResult.assets.mapNotNull {
                createWrappedAsset(
                    asset = it,
                    assetSourceType = content.sourceType,
                    assetType = content.assetType,
                )
            }
            val assets = if (assetsData.page == 0) resultAssets else assetsData.assets + resultAssets
            uiStateFlow.update {
                it.copy(
                    assetsData = it.assetsData.copy(
                        canPaginate = canPaginate,
                        page = if (canPaginate) assetsData.page + 1 else assetsData.page,
                        assets = assets,
                        assetsLoadState = if (assets.isEmpty()) {
                            if (searchQuery.isNotEmpty()) AssetsLoadState.EmptySearchResult else AssetsLoadState.EmptyResult
                        } else {
                            AssetsLoadState.Idle
                        },
                    ),
                )
            }
        }.onFailure {
            if (it is CancellationException) {
                return@launch
            }
            uiStateFlow.update {
                it.copy(
                    assetsData = assetsData.copy(
                        assetsLoadState = if (assetsData.page == 0) AssetsLoadState.Error else AssetsLoadState.PaginationError,
                    ),
                )
            }
        }
    }

    private fun loadContent(
        categoryData: LibraryCategoryStackData,
        content: LibraryContent.Sections,
    ) = viewModelScope.launch {
        val uiStateFlow = categoryData.uiStateFlow
        if (uiStateFlow.value.loadState != CategoryLoadState.Idle && !categoryData.dirty) return@launch
        val stackIndex = categoryData.dataStack.lastIndex
        val loadingSectionItemsList = mutableListOf<LibrarySectionItem>()
        categoryData.dirty = false
        uiStateFlow.update {
            val searchEnabled = supportsSearch(content)
            var state = it.copy(
                titleRes = content.titleRes,
                title = null,
                isRoot = categoryData.dataStack.size == 1,
                loadState = CategoryLoadState.Loading,
                sectionItems = listOf(LibrarySectionItem.Loading(stackIndex = stackIndex)),
                isSearchEnabled = searchEnabled,
            )
            if (!searchEnabled) {
                state = state.copy(searchText = "", isInSearchMode = false)
            }
            state
        }
        val context = editor.activity
        val registeredSourceIds = engine.asset.findAllSources().toSet()
        content.sections.forEachIndexed { sectionIndex, configured ->
            // Only query registered sources, including in the combined Text preview in Elements.
            val section = if (configured.assetType == AssetType.TextStylePreset || configured.groupTitleKeyPrefix != null) {
                val sources = configured.sourceTypes.filter { it.sourceId in registeredSourceIds }
                if (sources.isEmpty()) return@forEachIndexed
                configured.copy(sourceTypes = sources)
            } else {
                configured
            }
            val sectionTitleRes = section.titleRes
            // Resolve sub-sections first so we can decide whether to emit the umbrella header.
            val subSections: List<LibraryContent.Section> = if (section.addGroupedSubSections) {
                // A source that reports no groups (or is not registered, making getGroups fail)
                // falls back to a single flat section.
                runCatching { engine.asset.getGroups(section.sourceTypes[0].sourceId) }
                    .getOrNull()
                    .orEmpty()
                    .map { group -> section.copy(groups = listOf(group), addGroupedSubSections = false) }
                    .ifEmpty { listOf(section) }
            } else {
                listOf(section)
            }
            // Per-group headers replace the umbrella header when the group expansion succeeded.
            val hasPerGroupHeaders = section.groupTitleKeyPrefix != null &&
                subSections.any { it.groups?.singleOrNull() != null }
            if (sectionTitleRes != null && !hasPerGroupHeaders) {
                val uploadSource = if (section.showUpload) {
                    section.sourceTypes.singleOrNull() as? UploadAssetSourceType
                } else {
                    null
                }
                val shouldShowUpload = uploadSource?.let { source ->
                    when (source) {
                        AssetSourceType.ImageUploads, AssetSourceType.VideoUploads -> {
                            SystemGalleryPermission.hasPermission(context, source.mimeTypeFilter)
                        }
                        else -> true
                    }
                } ?: false

                val systemGallerySource = section.sourceTypes.singleOrNull() as? SystemGalleryAssetSourceType

                LibrarySectionItem.Header(
                    stackIndex = stackIndex,
                    sectionIndex = sectionIndex,
                    titleRes = sectionTitleRes,
                    uploadAssetSourceType = if (shouldShowUpload) uploadSource else null,
                    systemGalleryAssetSourceType = systemGallerySource,
                    expandContent = section.expandContent,
                ).let(loadingSectionItemsList::add)
            }
            subSections.forEachIndexed { subSectionIndex, subSection ->
                // When a groupTitleKeyPrefix is set, each sub-section gets its own header and
                // expanded grid, both carrying the same resolved group title (raw group id when the
                // group has no translation), so the expanded sheet is titled after the group as well.
                val groupTitleKeyPrefix = section.groupTitleKeyPrefix
                val subSectionGroup = subSection.groups?.singleOrNull()
                var contentSection = subSection
                if (groupTitleKeyPrefix != null && subSectionGroup != null) {
                    val groupTitle = resolveGroupTitle(context, groupTitleKeyPrefix, subSectionGroup)
                    val groupExpandContent = LibraryContent.Grid(
                        titleRes = sectionTitleRes ?: 0,
                        sourceType = section.sourceTypes[0],
                        groups = listOf(subSectionGroup),
                        assetType = section.assetType,
                        title = groupTitle,
                    )
                    contentSection = subSection.copy(expandContent = groupExpandContent)
                    LibrarySectionItem.Header(
                        stackIndex = stackIndex,
                        sectionIndex = sectionIndex,
                        titleRes = sectionTitleRes ?: 0,
                        title = groupTitle,
                        uploadAssetSourceType = null,
                        systemGalleryAssetSourceType = null,
                        expandContent = groupExpandContent,
                        subSectionIndex = subSectionIndex,
                    ).let(loadingSectionItemsList::add)
                }
                LibrarySectionItem.ContentLoading(
                    stackIndex = stackIndex,
                    sectionIndex = sectionIndex,
                    subSectionIndex = subSectionIndex,
                    section = contentSection,
                ).let(loadingSectionItemsList::add)
            }
        }

        uiStateFlow.update {
            it.copy(loadState = CategoryLoadState.LoadingSections, sectionItems = loadingSectionItemsList)
        }

        coroutineScope {
            uiStateFlow.value
                .sectionItems
                .filterIsInstance<LibrarySectionItem.ContentLoading>()
                .map { content ->
                    val section = content.section
                    async {
                        var total = 0
                        val updatedContent = section.sourceTypes.map { source ->
                            async {
                                runCatching {
                                    source to
                                        findAssets(
                                            sourceId = source.sourceId,
                                            query = uiStateFlow.value.searchText,
                                            groups = section.groups,
                                            perPage = section.count,
                                        )
                                }
                            }
                        }.awaitAll()
                            .mapNotNull { it.getOrNull() }
                            .takeIf { it.isNotEmpty() }
                            ?.onEach { (_, findResult) ->
                                total = runCatching {
                                    Math.addExact(total, findResult.total)
                                }.getOrNull() ?: Int.MAX_VALUE
                            }
                            // Round-robin across the sources so a multi-source preview shows a mix of
                            // every source instead of exhausting the first one. Identical to plain
                            // concatenation when the section has a single source.
                            ?.let { results ->
                                interleaveBySource(
                                    results.map { (source, findResult) ->
                                        findResult.assets.map { asset -> source to asset }
                                    },
                                )
                            }
                            ?.filterNot { (source, _) ->
                                section.excludedPreviewSourceTypes?.contains(source) == true
                            }
                            ?.take(section.count)
                            ?.mapNotNull { (source, asset) ->
                                createWrappedAsset(asset, source, section.assetType)
                            }?.let { wrappedAssets ->
                                LibrarySectionItem.Content(
                                    stackIndex = stackIndex,
                                    sectionIndex = content.sectionIndex,
                                    subSectionIndex = content.subSectionIndex,
                                    wrappedAssets = wrappedAssets,
                                    assetType = section.assetType,
                                    sourceTypes = section.sourceTypes,
                                    expandContent = if (total > wrappedAssets.size) section.expandContent else null,
                                )
                            } ?: LibrarySectionItem.Error(
                            stackIndex = stackIndex,
                            sectionIndex = content.sectionIndex,
                            subSectionIndex = content.subSectionIndex,
                            assetType = section.assetType,
                        )

                        uiStateFlow.update {
                            it.copy(
                                sectionItems = it.sectionItems.map { item ->
                                    when {
                                        item is LibrarySectionItem.Header &&
                                            item.sectionIndex == content.sectionIndex &&
                                            (item.subSectionIndex == null || item.subSectionIndex == content.subSectionIndex) -> {
                                            // Umbrella headers span all sub-sections; sum their totals.
                                            item.copy(
                                                count = runCatching {
                                                    Math.addExact(item.count ?: 0, total)
                                                }.getOrNull() ?: Int.MAX_VALUE,
                                            )
                                        }

                                        item is LibrarySectionItem.ContentLoading &&
                                            item.sectionIndex == content.sectionIndex &&
                                            item.subSectionIndex == content.subSectionIndex -> {
                                            updatedContent
                                        }

                                        else -> item
                                    }
                                },
                            )
                        }
                    }
                }
        }.awaitAll()

        uiStateFlow.update {
            it.copy(loadState = CategoryLoadState.Success)
        }
    }

    /**
     * Interleaves per-source asset lists in round-robin order (first of each source, then second of
     * each, …). Empty sources are skipped. For a single source the result equals the input list.
     */
    private fun <T> interleaveBySource(lists: List<List<T>>): List<T> {
        if (lists.size <= 1) return lists.flatten()
        val result = ArrayList<T>(lists.sumOf { it.size })
        val maxSize = lists.maxOfOrNull { it.size } ?: 0
        for (index in 0 until maxSize) {
            for (list in lists) {
                list.getOrNull(index)?.let(result::add)
            }
        }
        return result
    }

    private suspend fun createWrappedAsset(
        asset: Asset,
        assetSourceType: AssetSourceType,
        assetType: AssetType,
    ): WrappedAsset? = when {
        // Filter none items as we display ourselves.
        // Note that asset sources are not consistent, meaning not all sources have none item.
        asset.meta?.get("type") == "none" -> null
        assetType == AssetType.Text -> WrappedAsset.TextAsset(
            asset = asset,
            assetSourceType = assetSourceType,
            assetType = assetType,
            fontData = asset.getMeta("fontFamily")
                ?.let { typefaceProvider.provideTypeface(engine, it) }
                ?.let { fontDataMapper.getFontData(it, asset.getMeta("fontWeight")?.toInt()) },
        )
        else -> WrappedAsset.GenericAsset(
            asset = withDrawnSvgThumbnail(asset),
            assetType = assetType,
            assetSourceType = assetSourceType,
        )
    }

    /**
     * @return [asset] with a thumbnail that the engine drew, when it is an SVG image whose thumbnail is the SVG file
     * itself. The image loader of the cards has no SVG decoder. Otherwise, or when the engine cannot draw it, [asset].
     */
    private suspend fun withDrawnSvgThumbnail(asset: Asset): Asset {
        val uri = asset.getUri()
        if (asset.getMeta("mimeType") != SVG_MIME_TYPE || asset.getThumbnailUri() != uri) return asset
        // One file per image, so a later library or session reuses it.
        val digest = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()).joinToString("") { "%02x".format(it) }
        val file = File(Environment.getEditorCacheDir(), "svg-thumbnail-$digest.webp")
        val drawn = withContext(Dispatchers.IO) { file.exists() } ||
            runCatching { drawThumbnail(uri, file) }
                .onFailure {
                    if (it is CancellationException) throw it
                    Log.w(TAG, "The engine could not draw the thumbnail of $uri", it)
                }
                .getOrDefault(false)
        return if (drawn) asset.copy(meta = asset.meta.orEmpty() + ("thumbUri" to Uri.fromFile(file).toString())) else asset
    }

    /**
     * Draws a WebP preview of the image at [uri] into [file] on a hidden block, because the engine draws only blocks in
     * the scene. The block is a child of the scene, not of a page, so the pages keep their children. It joins the scene
     * only after its image loaded, so that an undo step taken meanwhile is unlikely to contain it.
     *
     * @return whether it drew the preview. It does not when the scene cannot hold the block.
     */
    private suspend fun drawThumbnail(
        uri: String,
        file: File,
    ): Boolean {
        val scene = engine.scene.get() ?: return false
        val block = engine.block.create(DesignBlockType.Graphic)
        try {
            // A block that the scope forbids to destroy would stay in the scene.
            if (!engine.block.isAllowedByScope(block, "lifecycle/destroy")) return false
            engine.block.setVisible(block, false)
            engine.block.setShape(block, engine.block.createShape(ShapeType.Rect))
            val fill = engine.block.createFill(FillType.Image)
            engine.block.setFill(block, fill)
            engine.block.setString(fill, "fill/image/imageFileURI", uri)
            engine.block.setContentFillMode(block, ContentFillMode.CONTAIN)
            engine.block.setWidth(block, SVG_THUMBNAIL_SIZE)
            engine.block.setHeight(block, SVG_THUMBNAIL_SIZE)
            engine.block.forceLoadResources(listOf(block))
            engine.block.appendChild(parent = scene, child = block)
            val preview = engine.block.exportPreview(block)
            val bytes = ByteArray(preview.remaining()).also { preview.get(it) }
            return withContext(Dispatchers.IO) {
                file.parentFile?.mkdirs()
                // A rename, so that a write that stops halfway leaves no file to reuse. Two sections can draw the same
                // image at once, so each write has its own temporary file, and the later rename can fail.
                val partial = File.createTempFile("svg-thumbnail-", ".partial", file.parentFile)
                partial.writeBytes(bytes)
                partial.renameTo(file) || file.exists().also { partial.delete() }
            }
        } finally {
            if (engine.block.isValid(block)) engine.block.destroy(block)
        }
    }

    private suspend fun findAssets(
        sourceId: String,
        perPage: Int,
        query: String,
        page: Int = 0,
        groups: List<String>? = null,
    ): FindAssetsResult = engine.asset.findAssets(
        sourceId = sourceId,
        query = FindAssetsQuery(
            perPage = perPage,
            query = query,
            page = page,
            groups = groups,
            locale = editor.currentLanguageCode,
        ),
    )

    private fun onDrillDown(
        currentLibrary: LibraryCategory,
        expandContent: LibraryContent?,
    ) {
        modifyDataStack(currentLibrary) { dataStack ->
            dataStack.push(expandContent)
        }
    }

    private fun onPopStack(currentLibrary: LibraryCategory) {
        modifyDataStack(currentLibrary) { dataStack ->
            dataStack.pop()
        }
    }

    private fun modifyDataStack(
        libraryCategory: LibraryCategory,
        action: (dataStack: Stack<LibraryContent>) -> Unit,
    ) {
        val categoryData = getLibraryCategoryData(libraryCategory)
        categoryData.searchJob?.cancel()
        categoryData.fetchJob?.cancel()

        action(categoryData.dataStack)
        categoryData.dirty = true
        categoryData.uiStateFlow.update {
            it.copy(assetsData = AssetsData())
        }
        onFetch(libraryCategory)
    }

    private fun supportsSearch(content: LibraryContent): Boolean = when (content) {
        is LibraryContent.Grid -> content.sourceType !is SystemGalleryAssetSourceType
        is LibraryContent.Sections -> content.sections.any { section ->
            section.sourceTypes.any { source -> source !is SystemGalleryAssetSourceType }
        }
    }

    private suspend fun uploadToAssetSource(
        assetSourceType: UploadAssetSourceType,
        uri: Uri,
        duration: Duration? = null,
    ): Asset? {
        Log.d(TAG, "uploadToAssetSource start source=${assetSourceType.sourceId} uri=$uri duration=$duration")
        if (assetSourceType.sourceId !in engine.asset.findAllSources()) {
            Log.d(TAG, "uploadToAssetSource skipped: source not registered: ${assetSourceType.sourceId}")
            return null
        }
        val uuid = UUID.randomUUID().toString()
        val uriString = uri.toString()
        val meta = mutableMapOf(
            "uri" to uriString,
        )
        resolveMimeType(uri, assetSourceType)?.let { meta["mimeType"] = it }
        var label: String? = null

        when (assetSourceType) {
            AssetSourceType.AudioUploads -> {
                meta["kind"] = "audio"
                meta["blockType"] = "//ly.img.ubq/audio"
                Environment.getMediaMetadataExtractor().getAudioMetadata(uri)?.let {
                    label = it.title
                    meta["duration"] = it.duration ?: "0"
                    if (it.artworkUri != null) {
                        meta["thumbUri"] = it.artworkUri
                    }
                }
            }

            AssetSourceType.ImageUploads -> {
                meta["thumbUri"] = uriString
                meta["kind"] = "image"
                meta["fillType"] = FillType.Image.key
                getImageDimensions(uri)?.let { (width, height) ->
                    meta["width"] = width.toString()
                    meta["height"] = height.toString()
                }
            }

            AssetSourceType.VideoUploads -> {
                meta["kind"] = "video"
                meta["fillType"] = FillType.Video.key
                Environment.getMediaMetadataExtractor().getVideoMetadata(uri)?.let {
                    meta["thumbUri"] = it.thumbUri
                    meta["width"] = it.width
                    meta["height"] = it.height
                    (it.duration ?: duration?.inWholeSeconds?.toString())?.let { metaDuration ->
                        meta["duration"] = metaDuration
                    }
                }
            }
        }

        val assetDefinition = AssetDefinition(
            id = uuid,
            meta = meta,
            label = if (label != null) mapOf(editor.currentLanguageCode to label!!) else null,
        ).let {
            val onUpload = requireNotNull(editor.configuration.value?.onUpload)
            onUpload.invoke(editorScope, it, assetSourceType)
        }

        Log.d(TAG, "uploadToAssetSource metaPrepared source=${assetSourceType.sourceId} uuid=$uuid meta=${assetDefinition.meta}")

        engine.asset.addAsset(
            sourceId = assetSourceType.sourceId,
            asset = assetDefinition,
        )
        Log.d(TAG, "uploadToAssetSource assetAdded source=${assetSourceType.sourceId} uuid=$uuid")
        val result = findAssets(assetSourceType.sourceId, perPage = 10, query = label ?: uuid)
        val uploadedAsset = result.assets.first { it.id == uuid }
        Log.d(TAG, "uploadToAssetSource resolvedAsset id=${uploadedAsset.id} meta=${uploadedAsset.meta}")
        return uploadedAsset
    }

    private fun resolveMimeType(
        uri: Uri,
        assetSourceType: UploadAssetSourceType,
    ): String? {
        val resolver = editor.activity.contentResolver
        val direct = resolver.getType(uri)
        if (!direct.isNullOrBlank()) return direct

        val extension = MimeTypeMap.getFileExtensionFromUrl(uri.toString())
            ?.lowercase(Locale.ROOT)
        if (!extension.isNullOrBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)?.let { return it }
        }

        return when (assetSourceType) {
            AssetSourceType.ImageUploads -> "image/jpeg"
            AssetSourceType.VideoUploads -> "video/mp4"
            AssetSourceType.AudioUploads -> "audio/mpeg"
            else -> null
        }
    }

    private suspend fun applySystemGalleryGalleryAsset(asset: Asset): Triple<AssetSourceType, Asset, DesignBlock>? {
        val uriString = asset.getMeta("uri") ?: run {
            Log.w(TAG, "fallbackApplyGalleryAsset missing uri meta for assetId=${asset.id}")
            return null
        }
        val uri = runCatching { Uri.parse(uriString) }.getOrElse {
            Log.w(TAG, "fallbackApplyGalleryAsset invalid uri=$uriString assetId=${asset.id}", it)
            return null
        }
        val kind = asset.getMeta("kind")
        val uploadSource = if (kind == "video") {
            AssetSourceType.VideoUploads
        } else {
            AssetSourceType.ImageUploads
        }
        Log.d(TAG, "fallbackApplyGalleryAsset uploadSource=${uploadSource.sourceId} uri=$uri kind=$kind")

        val uploadedAsset = uploadToAssetSource(uploadSource, uri) ?: return null
        val designBlock = runCatching {
            engine.asset.applyAssetSourceAsset(uploadSource.sourceId, uploadedAsset)
        }.onFailure {
            Log.w(
                TAG,
                "fallbackApplyGalleryAsset apply failed uploadSource=${uploadSource.sourceId} assetId=${uploadedAsset.id}",
                it,
            )
        }.getOrNull() ?: return null
        runCatching { engine.asset.assetSourceContentsChanged(uploadSource.sourceId) }
        return Triple(uploadSource, uploadedAsset, designBlock)
    }

    private suspend fun getImageDimensions(uri: Uri): Pair<Int, Int>? {
        val result = imageLoader.execute(Environment.newImageRequest(uri))
        val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return null
        val width = bitmap.width
        val height = bitmap.height
        return width to height
    }

    companion object {
        private const val TAG = "LibraryViewModel"
        private const val VOICEOVER_KIND = "voiceover"
        private const val MAX_PLACEMENT_OFFSET = 0.08f
        private const val SVG_MIME_TYPE = "image/svg+xml"

        // The engine scales a preview down to 512 x 512 pixels, and the cards are square.
        private const val SVG_THUMBNAIL_SIZE = 512f
    }
}
