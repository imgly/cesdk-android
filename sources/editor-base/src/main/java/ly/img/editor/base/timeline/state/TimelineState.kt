package ly.img.editor.base.timeline.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ly.img.editor.base.engine.getPlaybackControlBlock
import ly.img.editor.base.engine.getPlaybackReversed
import ly.img.editor.base.engine.isParentBackgroundTrack
import ly.img.editor.base.timeline.clip.Clip
import ly.img.editor.base.timeline.clip.ClipType
import ly.img.editor.base.timeline.dragdrop.DragDropState
import ly.img.editor.base.timeline.dragdrop.DragDropStore
import ly.img.editor.base.timeline.thumbnail.ThumbnailsManager
import ly.img.editor.base.timeline.track.Track
import ly.img.editor.base.timeline.track.TransitionSeam
import ly.img.editor.base.timeline.track.sortedClips
import ly.img.editor.base.timeline.view.AddAudioButton
import ly.img.editor.base.timeline.view.AddClipButton
import ly.img.editor.base.timeline.view.TimelineView
import ly.img.editor.core.UnstableEditorApi
import ly.img.editor.core.component.EditorComponent
import ly.img.editor.core.component.HorizontalListBuilder
import ly.img.editor.core.component.Timeline
import ly.img.editor.core.component.TimelineOwner
import ly.img.editor.core.component.data.TimelineHeight
import ly.img.editor.core.event.EditorEvent
import ly.img.editor.core.ui.engine.BlockKind
import ly.img.editor.core.ui.engine.Scope
import ly.img.editor.core.ui.engine.getCurrentPage
import ly.img.editor.core.ui.engine.getFillType
import ly.img.editor.core.ui.engine.getKindEnum
import ly.img.editor.core.ui.engine.isFillLooping
import ly.img.editor.core.ui.utils.EPS_DURATION
import ly.img.engine.BlockState
import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockEvent
import ly.img.engine.DesignBlockType
import ly.img.engine.Engine
import ly.img.engine.EngineException
import ly.img.engine.FillType
import kotlin.time.Duration
import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Duration.Companion.seconds

private const val VOICEOVER_KIND = "voiceover"

@OptIn(UnstableEditorApi::class)
class TimelineState(
    private val engine: Engine,
    private val coroutineScope: CoroutineScope,
    private val onEvent: (EditorEvent) -> Unit,
) : TimelineOwner {
    var selectedClip: Clip? by mutableStateOf(null)
        private set

    var totalDuration: Duration by mutableStateOf(0.seconds)
        private set

    val animationPreview = AnimationPreview(engine, coroutineScope)
    val playerState = PlayerState(engine, animationPreview::stop)
    val dataSource = TimelineDataSource()
    val zoomState = TimelineZoomState()
    val dragDrop = DragDropStore(
        foregroundTracks = { dataSource.tracks },
        findClip = { dataSource.findClip(it) },
    )
    private val thumbnailsManager = ThumbnailsManager(engine, coroutineScope)

    private val page = engine.getCurrentPage()

    private var pageChildren: List<DesignBlock> = emptyList()

    init {
        // A block state change emits no block event, so refresh(events) never sees it.
        coroutineScope.launch {
            engine.block.onStateChanged(emptyList()).collect(::refreshPendingStates)
        }
    }

    fun getThumbnailProvider(designBlock: DesignBlock) = thumbnailsManager.getProvider(designBlock)

    internal fun transitionTrimCaps(clip: Clip): TransitionTrimCaps =
        if (clip.transitionTrimLead == ZERO && clip.transitionTrimTail == ZERO) TransitionTrimCaps() else engine.transitionTrimCaps(clip.id)

    fun setZoom(zoom: Float) {
        zoomState.setZoom(zoom)
        updateTransitionSeams()
    }

    fun refresh(events: List<DesignBlockEvent>) {
        if (consumeSuppressedRefresh()) return

        val affectedTracks = applyEngineEvents(events)

        val selectionTracks = updateSelection(engine.block.findAllSelected().firstOrNull())
        updateDuration()
        if (affectedTracks.isNotEmpty() || selectionTracks.isNotEmpty()) {
            updateTransitionSeams(affectedTracks + selectionTracks)
        }
        playerState.refresh()
        clearOverridesIfIdle()
    }

    /**
     * Synchronous full rebuild of [dataSource] from engine state, in the same call stack
     * as the engine writes that just landed. Lighter than [onHistoryUpdated]: skips [refreshThumbnails],
     * because drop commits change clip position but not content or duration, so existing thumbnails stay valid.
     */
    fun forceRefresh() {
        rebuildFromEngine()
    }

    fun refreshThumbnails() {
        dataSource.allClips().forEach { clip ->
            val width = zoomState.toDp(clip.duration)
            thumbnailsManager.refreshThumbnails(clip, width)
        }
    }

    /** Skips text and caption labels, which render the same at any zoom. */
    fun refreshZoomDependentThumbnails() {
        dataSource.allClips().forEach { clip ->
            if (clip.clipType == ClipType.Text || clip.clipType == ClipType.Caption) return@forEach
            thumbnailsManager.refreshThumbnails(clip, zoomState.toDp(clip.duration))
        }
    }

    fun onHistoryUpdated() {
        // Rebuild clips from engine state first. Voiceover recording mutates a draft audio block
        // in place, so a provider-only refresh can otherwise keep stale draft metadata.
        rebuildFromEngine()
        refreshThumbnails()
    }

    fun clampPlayheadPositionToSelectedClip() {
        val clip = selectedClip ?: return
        if (engine.block.isVisibleAtCurrentPlaybackTime(clip.id)) return
        val currentPlayheadPosition = playerState.playheadPosition
        val startTime = clip.timeOffset
        val clipIn = startTime + EPS_DURATION
        // Go back a tiny bit so that we’re at the end of this clip and not at the beginning of the next.
        val clipOut = startTime + clip.duration - EPS_DURATION

        val clampedTime = if (currentPlayheadPosition < clipIn) {
            clipIn
        } else if (currentPlayheadPosition > clipOut) {
            clipOut
        } else {
            // No need to clamp if clip is already within range
            return
        }

        playerState.setPlaybackTime(clampedTime)
    }

    /**
     * Bail out of the async rebuild when [DragDropStore.markSuppressNextEngineEventRefresh]
     * has armed the suppression flag. [updateDuration] still runs because the same async
     * batch may carry an unrelated duration update that would otherwise be dropped.
     *
     * @return `true` when the flag was consumed and the caller should return.
     */
    private fun consumeSuppressedRefresh(): Boolean {
        if (!dragDrop.consumeSuppressNextEngineEventRefresh()) return false
        updateDuration()
        clearOverridesIfIdle()
        return true
    }

    /**
     * Reconcile [dataSource] with engine state for the event batch. Full rebuild if
     * block order changed or any block was created/destroyed; otherwise targeted
     * per-clip updates for UPDATED events.
     */

    /** @return tracks whose seam geometry may have changed. */
    private fun applyEngineEvents(events: List<DesignBlockEvent>): Set<Track> {
        cleanUpEmptyTracks()

        val blocks = engine.block.getChildren(page)

        if (blocks != pageChildren ||
            events.find {
                it.type == DesignBlockEvent.Type.CREATED || it.type == DesignBlockEvent.Type.DESTROYED
            } != null
        ) {
            pageChildren = blocks
            refresh()
            return dataSource.allTracks().toSet()
        } else {
            // dedup updated blocks in a single pass — no intermediate list
            val processed = HashSet<DesignBlock>()
            val affectedTracks = linkedSetOf<Track>()
            events.forEach { event ->
                if (event.type == DesignBlockEvent.Type.UPDATED && processed.add(event.block)) {
                    dataSource.findClip(event.block)?.let {
                        refresh(it.id, it)
                        affectedTracks += dataSource.findTrack(it)
                    }
                }
            }
            return affectedTracks
        }
    }

    private fun refreshPendingStates(designBlocks: List<DesignBlock>) {
        designBlocks.forEach { designBlock ->
            val clip = dataSource.findClip(designBlock) ?: return@forEach
            if (!engine.block.isValid(clip.id)) return@forEach
            val isPending = isPending(clip.id, clip.clipType, wasPending = clip.isPending)
            if (clip.isPending == isPending) return@forEach
            val updatedClip = clip.copy(isPending = isPending)
            updateClip(dataSource.findTrack(clip), updatedClip, clip)
            if (selectedClip?.id == updatedClip.id) {
                selectedClip = updatedClip
            }
        }
    }

    /**
     * Only audio and video clips read the state of their block. A text or caption block is pending while its font
     * loads, and a caption track can hold hundreds of clips. The state of a video clip's block includes its fill, which
     * is pending while the engine decodes a frame after a seek, so the clip would flicker during playback. While the
     * fill is pending, a video clip therefore keeps [wasPending].
     */
    private fun isPending(
        designBlock: DesignBlock,
        clipType: ClipType,
        wasPending: Boolean,
    ): Boolean = when (clipType) {
        ClipType.Audio -> engine.block.getState(designBlock) is BlockState.Pending
        ClipType.Video -> if (engine.block.getFill(designBlock)?.let { engine.block.getState(it) } is BlockState.Pending) {
            wasPending
        } else {
            engine.block.getState(designBlock) is BlockState.Pending
        }
        else -> false
    }

    /**
     * Clears drag-drop preview overrides. Stale once [dataSource] reflects committed engine state.
     * Skipped while dragging — a mid-drag refresh would otherwise wipe in-flight preview.
     */
    private fun clearOverridesIfIdle() {
        if (dragDrop.phase !is DragDropState.Dragging) {
            dragDrop.clearPreview()
        }
    }

    /** Rebuild [dataSource] from engine state and refresh selection / duration / player. */
    private fun rebuildFromEngine() {
        cleanUpEmptyTracks()
        pageChildren = engine.block.getChildren(page)
        refresh()
        updateSelection(engine.block.findAllSelected().firstOrNull())
        updateDuration()
        updateTransitionSeams()
        playerState.refresh()
    }

    private fun updateSelection(designBlock: DesignBlock?): Set<Track> {
        val newClip = if (designBlock == null) {
            null
        } else {
            dataSource.findClip(designBlock)
        }
        val previousClip = selectedClip
        selectedClip = newClip

        if (newClip?.id == previousClip?.id) return emptySet()

        val affectedTracks = buildSet {
            previousClip
                ?.let { dataSource.findClip(it.id) }
                ?.let { add(dataSource.findTrack(it)) }
            newClip?.let { add(dataSource.findTrack(it)) }
        }

        if (newClip != null) {
            playerState.pause()
        }

        return affectedTracks
    }

    private fun updateTransitionSeams(tracks: Iterable<Track> = dataSource.allTracks().toList()) {
        val selectedClipId = selectedClip?.id
        val playbackDuration = totalDuration
        tracks.forEach { track ->
            val clipsById = track.clips.associateBy { it.id }
            val transitionPairs = mutableMapOf<Pair<DesignBlock, DesignBlock>, TransitionPairGeometry>()

            fun transitionPair(
                outgoing: DesignBlock,
                incoming: DesignBlock,
            ): TransitionPairGeometry {
                return transitionPairs.getOrPut(outgoing to incoming) {
                    val outgoingClip = clipsById[outgoing] ?: return@getOrPut TransitionPairGeometry()
                    val incomingClip = clipsById[incoming] ?: return@getOrPut TransitionPairGeometry()
                    val canShow = engine.canShowTransition(
                        outgoing = outgoing,
                        incoming = incoming,
                        outgoingEnd = outgoingClip.rawTimeOffset + outgoingClip.rawDuration,
                        incomingStart = incomingClip.rawTimeOffset,
                    )
                    if (!canShow) return@getOrPut TransitionPairGeometry()

                    val transition = engine.block.getTransition(outgoing)
                    val hasTransition = engine.block.isValid(transition)
                    val duration = if (hasTransition && engine.block.getType(transition) != "//ly.img.ubq/transition/none") {
                        minOf(engine.block.getDuration(transition).seconds, outgoingClip.rawDuration / 2, incomingClip.rawDuration / 2)
                            .coerceAtLeast(ZERO)
                    } else {
                        ZERO
                    }
                    TransitionPairGeometry(
                        canShow = true,
                        hasTransition = hasTransition,
                        joined = duration > ZERO,
                        overlap = if (duration > ZERO && engine.transitionOverlapApplies(outgoing, incoming)) {
                            duration
                        } else {
                            ZERO
                        },
                    )
                }
            }
            val trims = clipsById.keys.associateWith { TransitionTrim() }.toMutableMap()
            val engineSiblings = track.clips.firstOrNull()?.id
                ?.let(engine.block::getParent)
                ?.let(engine.block::getChildren)
                .orEmpty()
            val joinedPredecessors = mutableMapOf<DesignBlock, DesignBlock>()
            engineSiblings.zipWithNext().forEach pairLoop@{ (outgoing, incoming) ->
                val pair = transitionPair(outgoing, incoming)
                if (pair.joined) {
                    joinedPredecessors[incoming] = outgoing
                }
                val overlap = pair.overlap
                if (overlap == ZERO) return@pairLoop
                trims[outgoing] = trims.getValue(outgoing).copy(tail = overlap / 2)
                trims[incoming] = trims.getValue(incoming).copy(lead = overlap / 2)
            }

            // Transition blocks emit their own engine events, not clip events. Refresh the
            // transition-derived clip state here so a selected clip's trim handles never retain
            // the pre-transition geometry.
            track.clips.indices.forEach { index ->
                val clip = track.clips[index]
                val transitionTrim = trims.getValue(clip.id)
                val duration = (
                    clip.rawDuration - transitionTrim.lead - transitionTrim.tail
                ).coerceAtLeast(ZERO)
                val timeOffset = clip.rawTimeOffset + transitionTrim.lead
                if (clip.duration != duration ||
                    clip.timeOffset != timeOffset ||
                    clip.transitionTrimLead != transitionTrim.lead ||
                    clip.transitionTrimTail != transitionTrim.tail ||
                    clip.joinedPredecessor != joinedPredecessors[clip.id]
                ) {
                    val updatedClip = clip.copy(
                        duration = duration,
                        timeOffset = timeOffset,
                        transitionTrimLead = transitionTrim.lead,
                        transitionTrimTail = transitionTrim.tail,
                        joinedPredecessor = joinedPredecessors[clip.id],
                    )
                    track.clips[index] = updatedClip
                    if (selectedClip?.id == updatedClip.id) {
                        selectedClip = updatedClip
                    }
                }
            }

            val sortedClips = track.sortedClips()
            val availableClipWidths = sortedClips.associate { clip ->
                clip.id to zoomState.toDp(clip.duration)
            }.toMutableMap()
            val seams = buildList {
                sortedClips.zipWithNext().forEach seamLoop@{ (outgoing, incoming) ->
                    val pair = transitionPair(outgoing.id, incoming.id)
                    val renderedOutgoingEnd = outgoing.timeOffset + outgoing.duration
                    val renderedIncomingStart = incoming.timeOffset
                    val renderedSeamTime = (renderedOutgoingEnd + renderedIncomingStart) / 2
                    if (selectedClipId == outgoing.id ||
                        selectedClipId == incoming.id ||
                        !pair.canShow ||
                        renderedSeamTime >= playbackDuration ||
                        renderedIncomingStart > renderedOutgoingEnd + 0.001.seconds
                    ) {
                        return@seamLoop
                    }

                    val largeSeamRadius = TimelineConfiguration.transitionSeamSize / 2
                    val hasSpaceForLargeSeam = listOf(outgoing, incoming).all { clip ->
                        (availableClipWidths.getValue(clip.id) - largeSeamRadius) >=
                            TimelineConfiguration.largeTransitionSeamMinFreeClipWidth
                    }
                    val isCompact = !hasSpaceForLargeSeam
                    if (isCompact && !pair.hasTransition) return@seamLoop

                    add(
                        TransitionSeam(
                            outgoingClip = outgoing,
                            incomingClip = incoming,
                            hasTransition = pair.hasTransition,
                            isCompact = isCompact,
                        ),
                    )
                    val seamRadius = if (isCompact) {
                        TimelineConfiguration.compactTransitionSeamSize / 2
                    } else {
                        largeSeamRadius
                    }
                    availableClipWidths[outgoing.id] = availableClipWidths.getValue(outgoing.id) - seamRadius
                    availableClipWidths[incoming.id] = availableClipWidths.getValue(incoming.id) - seamRadius
                }
            }
            if (seams != track.transitionSeams) {
                track.transitionSeams.apply {
                    clear()
                    addAll(seams)
                }
            }

            val leadingTransitionSeamSizes = seams.associate { seam ->
                seam.incomingClip.id to if (seam.isCompact) {
                    TimelineConfiguration.compactTransitionSeamSize
                } else {
                    TimelineConfiguration.transitionSeamSize
                }
            }
            track.clips.indices.forEach { index ->
                val clip = track.clips[index]
                val leadingTransitionSeamSize = leadingTransitionSeamSizes[clip.id]
                if (clip.leadingTransitionSeamSize != leadingTransitionSeamSize) {
                    val updatedClip = clip.copy(leadingTransitionSeamSize = leadingTransitionSeamSize)
                    track.clips[index] = updatedClip
                    if (selectedClip?.id == updatedClip.id) {
                        selectedClip = updatedClip
                    }
                }
            }
        }
    }

    private data class TransitionPairGeometry(
        val canShow: Boolean = false,
        val hasTransition: Boolean = false,
        val joined: Boolean = false,
        val overlap: Duration = ZERO,
    )

    private fun refresh() {
        dataSource.reset()
        pageChildren.forEach { refresh(it) }
        packBackgroundOffsets()
        thumbnailsManager.destroyProvidersExcept(
            dataSource.allClips()
                .mapTo(linkedSetOf()) { clip -> clip.id },
        )
    }

    /**
     * Pack BG clip offsets to the running cumulative duration. Engine `Track::layout()`
     * packs lazily — not inside `insertChild` — so a sync rebuild after a BG-target drop
     * reads stale offsets and the dragged clip flashes at its pre-drop position.
     */
    private fun packBackgroundOffsets() {
        val bgClips = dataSource.backgroundTrack.clips
        var cursor: Duration = Duration.ZERO
        for (i in bgClips.indices) {
            val clip = bgClips[i]
            if (clip.timeOffset != cursor) {
                bgClips[i] = clip.copy(timeOffset = cursor)
            }
            cursor += clip.duration
        }
    }

    private fun refresh(
        designBlock: DesignBlock,
        existingClip: Clip? = null,
        targetTrack: Track? = null,
    ) {
        if (!engine.block.isValid(designBlock)) {
            thumbnailsManager.destroyProvider(designBlock)
            return
        }

        val type = DesignBlockType.get(engine.block.getType(designBlock))
        if (type == DesignBlockType.Track || type == DesignBlockType.CaptionTrack) {
            val children = engine.block.getChildren(designBlock)
            if (children.isEmpty()) return
            if (engine.block.isPageDurationSource(designBlock)) {
                children.forEach { child ->
                    refresh(child, dataSource.findClip(child))
                }
            } else {
                val isCaptionTrack = type == DesignBlockType.CaptionTrack
                val track = if (isCaptionTrack) {
                    Track.caption(engineTrackId = designBlock)
                } else {
                    Track.engine(engineTrackId = designBlock)
                }
                addTrackForChildren(children, track, isCaptionTrack)
                children.forEach { child ->
                    refresh(child, dataSource.findClip(child), track)
                }
            }
            return
        }

        val blockType = engine.block.getType(designBlock)
        val fillType = engine.block.getFillType(designBlock)
        val isLooping = engine.block.isFillLooping(designBlock)
        val kind = engine.block.getKindEnum(designBlock)

        // Not every block in the engine has a timeline representation, so we just ignore other block types.
        val clipType = clipTypeOf(blockType = blockType, fillType = fillType, kind = kind) ?: return
        val title = if (clipType == ClipType.Audio) {
            runCatching { engine.block.getMetadata(designBlock, "name") }.getOrDefault("")
        } else {
            ""
        }

        val fillId = if (engine.block.supportsFill(designBlock)) {
            engine.block.getFill(designBlock)
        } else {
            null
        }
        val trimmableId = fillId ?: designBlock

        val shapeId = if (engine.block.supportsShape(designBlock)) {
            engine.block.getShape(designBlock)
        } else {
            null
        }

        val blurId = if (engine.block.supportsBlur(designBlock)) {
            engine.block.getBlur(designBlock)
        } else {
            null
        }

        val effectIds = if (engine.block.supportsEffects(designBlock)) {
            engine.block.getEffects(designBlock)
        } else {
            null
        }

        val isInBackgroundTrack = engine.block.isParentBackgroundTrack(designBlock)

        val rawDuration = engine.block.getDuration(designBlock).seconds
        val rawTimeOffset = engine.block.getTimeOffset(designBlock).seconds
        val transitionTrim = engine.transitionTrim(designBlock)
        val duration = (rawDuration - transitionTrim.lead - transitionTrim.tail).coerceAtLeast(ZERO)
        val timeOffset = rawTimeOffset + transitionTrim.lead
        val audioFileUri = if (clipType == ClipType.Audio) {
            runCatching { engine.block.getString(designBlock, "audio/fileURI") }.getOrDefault("")
        } else {
            ""
        }
        val isVoiceOver = clipType == ClipType.Audio &&
            runCatching { engine.block.getKind(designBlock) == VOICEOVER_KIND }.getOrDefault(false)
        val isBufferAudio = audioFileUri.startsWith("buffer://")
        val isLiveBufferRecording = isVoiceOver && isBufferAudio

        val allowsTrimming = engine.block.supportsTrim(trimmableId)
        val playbackControlBlock = engine.block.getPlaybackControlBlock(designBlock)
        val playbackSpeed = playbackControlBlock?.let(engine.block::getPlaybackSpeed) ?: 1f
        val isReversed = playbackControlBlock?.let { engine.block.getPlaybackReversed(it) } == true

        val trimOffset = if (allowsTrimming && !isLiveBufferRecording) {
            // The trimOffset isn't known until the resource has loaded
            try {
                engine.block.getTrimOffset(trimmableId).seconds
            } catch (ex: EngineException) {
                0.seconds
            }
        } else {
            0.seconds
        }

        var footageDuration: Duration? = null
        val isMuted: Boolean
        val volume: Float
        var hasLoaded = true

        if (clipType == ClipType.Audio || clipType == ClipType.Video) {
            // The total duration isn't known until the resource has loaded
            runCatching {
                engine.block.getAVResourceTotalDuration(trimmableId).seconds
            }.onSuccess {
                footageDuration = it
                hasLoaded = true
            }.onFailure {
                footageDuration = duration
                // The engine loads nothing for a buffer, so a forced load and refresh would retry forever.
                hasLoaded = isBufferAudio
                if (isBufferAudio) {
                    return@onFailure
                }
                // Currently, engine doesn't trigger an event when the resource is loaded. So, we force load and refresh explicitly
                // after waiting for it to load.
                coroutineScope.launch {
                    runCatching {
                        engine.block.forceLoadAVResource(trimmableId)
                        refresh(designBlock, dataSource.findClip(designBlock))
                    }
                }
            }
            isMuted = engine.block.isMuted(trimmableId)
            volume = engine.block.getVolume(trimmableId)
        } else {
            isMuted = false
            volume = 1.0f
        }

        val allowsSelecting = engine.block.isAllowedByScope(designBlock, Scope.EditorSelect)
        val allowsMoving = engine.block.isAllowedByScope(designBlock, Scope.LayerMove)
        val hasAudioResource = clipType == ClipType.Audio && audioFileUri.isNotBlank()
        val anyAnimationBlock = engine.block.getInAnimation(designBlock).takeIf { engine.block.isValid(it) }
            ?: engine.block.getOutAnimation(designBlock).takeIf { engine.block.isValid(it) }
            ?: engine.block.getLoopAnimation(designBlock).takeIf { engine.block.isValid(it) }
        val clip = Clip(
            id = designBlock,
            clipType = clipType,
            isVoiceOver = isVoiceOver,
            hasAudioResource = hasAudioResource,
            trimmableId = trimmableId,
            fillId = fillId,
            shapeId = shapeId,
            blurId = blurId,
            effectIds = effectIds,
            title = title,
            duration = duration,
            rawDuration = rawDuration,
            footageDuration = footageDuration,
            playbackSpeed = playbackSpeed,
            timeOffset = timeOffset,
            rawTimeOffset = rawTimeOffset,
            allowsTrimming = allowsTrimming,
            allowsSelecting = allowsSelecting,
            allowsMoving = allowsMoving,
            trimOffset = trimOffset,
            isMuted = isMuted,
            volume = volume,
            isInBackgroundTrack = isInBackgroundTrack,
            hasLoaded = hasLoaded,
            // An audio block has no fill and loops itself.
            isLooping = isLooping || (clipType == ClipType.Audio && engine.block.isLooping(designBlock)),
            isReversed = isReversed,
            hasAnimation = anyAnimationBlock != null,
            isLiveBufferRecording = isLiveBufferRecording,
            isPending = isPending(designBlock, clipType, wasPending = existingClip?.isPending == true),
            transitionTrimLead = transitionTrim.lead,
            transitionTrimTail = transitionTrim.tail,
        )

        // Find which track the clip will go to
        val track = if (clip.isInBackgroundTrack) {
            dataSource.backgroundTrack
        } else if (existingClip != null) {
            dataSource.findTrack(existingClip)
        } else if (targetTrack != null) {
            targetTrack
        } else {
            Track.standalone(clipBlock = designBlock)
        }

        updateClip(track, clip, existingClip)

        // If this is a freshly created non-background clip, we need to add the newly created track
        if (existingClip == null && !clip.isInBackgroundTrack && targetTrack == null) {
            if (clipType == ClipType.Audio) {
                dataSource.addAudioTrack(track)
            } else {
                dataSource.addTrack(track)
            }
        }
    }

    private fun addTrackForChildren(
        children: List<DesignBlock>,
        track: Track,
        isCaptionTrack: Boolean,
    ) {
        if (isCaptionTrack) {
            dataSource.addCaptionTrack(track)
            return
        }
        val isAudioTrack = children.all { child ->
            engine.block.getType(child) == DesignBlockType.Audio.key
        }
        if (isAudioTrack) {
            dataSource.addAudioTrack(track)
        } else {
            dataSource.addTrack(track)
        }
    }

    private fun updateClip(
        track: Track,
        newClip: Clip,
        existingClip: Clip?,
    ) {
        if (existingClip != null) {
            val oldTrack = dataSource.findTrack(existingClip)
            if (oldTrack !== track) {
                // Engine reparented the clip across dataSource tracks (e.g., "Move as
                // clip" out of a multi-clip foreground engine track into the background).
                oldTrack.clips.remove(existingClip)
                insertClipAtEngineIndex(track, newClip)
            } else {
                // By id, not by value: a Clip compares all of its fields, and a caption track can hold hundreds.
                val index = track.clips.indexOfFirst { it.id == existingClip.id }
                if (index >= 0) track.clips[index] = newClip
            }
            val audioResourceChanged = newClip.clipType == ClipType.Audio &&
                existingClip.hasAudioResource != newClip.hasAudioResource
            val audioLoadStateChanged = newClip.clipType == ClipType.Audio &&
                existingClip.hasLoaded != newClip.hasLoaded
            if (existingClip.duration != newClip.duration || audioResourceChanged || audioLoadStateChanged) {
                // This means that the duration of the clip has been updated.
                // Currently, the thumbnails are refreshed when a history event is created.
                // In certain scenarios, it may happen that the duration of the clip is updated after the call to onHistoryUpdated(),
                // this results in thumbnails being generated for the previous known duration.
                // So, we force a refresh again here.
                if (audioResourceChanged) {
                    thumbnailsManager.destroyProvider(newClip.id)
                }
                thumbnailsManager.refreshThumbnails(clip = newClip, width = zoomState.toDp(newClip.duration))
            }
        } else {
            track.clips.add(newClip)
        }
    }

    private fun insertClipAtEngineIndex(
        track: Track,
        clip: Clip,
    ) {
        val parent = checkNotNull(engine.block.getParent(clip.id))
        val engineIndex = engine.block.getChildren(parent).indexOf(clip.id)
        track.clips.add(engineIndex.coerceAtMost(track.clips.size), clip)
    }

    private fun cleanUpEmptyTracks() {
        engine.block.getChildren(page).forEach { block ->
            if (engine.block.isValid(block)) {
                val type = DesignBlockType.get(engine.block.getType(block))
                if ((type == DesignBlockType.Track || type == DesignBlockType.CaptionTrack) && engine.block.getChildren(block).isEmpty()) {
                    engine.block.destroy(block)
                }
            }
        }
    }

    private fun updateDuration() {
        val pageDuration = engine.block.getDuration(page).seconds
        val clipsDuration = dataSource.maxClipEnd()
        val hasBackgroundTrack = pageChildren.any { block ->
            engine.block.isValid(block) &&
                DesignBlockType.get(engine.block.getType(block)) == DesignBlockType.Track &&
                engine.block.isPageDurationSource(block)
        }
        totalDuration = if (hasBackgroundTrack) {
            pageDuration
        } else {
            maxOf(pageDuration, clipsDuration)
        }
    }

    @Composable
    override fun TimelineContent(
        addClipButton: EditorComponent<*>?,
        addAudioButton: EditorComponent<*>?,
        headerListBuilder: HorizontalListBuilder<EditorComponent<*>>,
        height: TimelineHeight,
        expanded: Boolean,
    ) {
        LaunchedEffect(Unit) {
            refresh(events = emptyList())
            if (thumbnailsManager.hasProviders().not()) {
                refreshThumbnails()
            }
        }
        TimelineView(
            timelineState = this,
            onEvent = onEvent,
            addClipButton = addClipButton,
            addAudioButton = addAudioButton,
            headerListBuilder = headerListBuilder,
            height = height,
            expanded = expanded,
        )
    }

    /**
     * The camera launches through a composable contract, so [onVideoCameraClick] hands its content
     * back here for the "Add Clip" button to render.
     */
    private var cameraContent: (@Composable () -> Unit)? by mutableStateOf(null)

    @Composable
    override fun AddClipButtonContent(button: Timeline.AddClipButton) {
        val content = cameraContent
        AddClipButton(button = button, cameraContent = content)
        // Rendered once: the contract launches on composition, so it must not run again.
        if (content != null) {
            cameraContent = null
        }
    }

    @Composable
    override fun AddAudioButtonContent(button: Timeline.AddAudioButton) {
        AddAudioButton(button = button)
    }
}

/**
 * The kind of clip that the timeline shows for a block of [blockType] with [fillType] and [kind], or null for a block
 * that has no row. A frame, a page inside a page, is a clip of its page, so it shows as the clip of its fill.
 */
internal fun clipTypeOf(
    blockType: String,
    fillType: FillType?,
    kind: BlockKind?,
): ClipType? = when {
    blockType == DesignBlockType.Caption.key -> ClipType.Caption
    fillType == FillType.Image -> when (kind) {
        BlockKind.Sticker -> ClipType.Sticker
        else -> ClipType.Image
    }
    fillType == FillType.Video -> when (kind) {
        BlockKind.AnimatedSticker -> ClipType.Sticker
        BlockKind.Gif, BlockKind.Apng -> ClipType.Image
        else -> ClipType.Video
    }
    blockType == DesignBlockType.Graphic.key || blockType == DesignBlockType.Page.key -> ClipType.Shape
    blockType == DesignBlockType.Text.key -> ClipType.Text
    blockType == DesignBlockType.Group.key -> ClipType.Group
    blockType == DesignBlockType.Audio.key -> ClipType.Audio
    else -> null
}
