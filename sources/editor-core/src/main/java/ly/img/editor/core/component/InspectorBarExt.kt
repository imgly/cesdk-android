@file:Suppress("UnusedReceiverParameter")

package ly.img.editor.core.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import ly.img.editor.core.EditorContext
import ly.img.editor.core.EditorScope
import ly.img.editor.core.R
import ly.img.editor.core.ScopedProperty
import ly.img.editor.core.component.data.ConicalGradientFill
import ly.img.editor.core.component.data.EditorIcon
import ly.img.editor.core.component.data.Fill
import ly.img.editor.core.component.data.GradientFill
import ly.img.editor.core.component.data.LinearGradientFill
import ly.img.editor.core.component.data.RadialGradientFill
import ly.img.editor.core.component.data.Selection
import ly.img.editor.core.component.data.SolidFill
import ly.img.editor.core.component.data.unsafeLazy
import ly.img.editor.core.compose.rememberLastValue
import ly.img.editor.core.configuration.remember
import ly.img.editor.core.event.EditorEvent
import ly.img.editor.core.iconpack.Adjustments
import ly.img.editor.core.iconpack.Animation
import ly.img.editor.core.iconpack.AsClip
import ly.img.editor.core.iconpack.AsOverlay
import ly.img.editor.core.iconpack.Blur
import ly.img.editor.core.iconpack.Captions
import ly.img.editor.core.iconpack.CropRotate
import ly.img.editor.core.iconpack.Delete
import ly.img.editor.core.iconpack.Duplicate
import ly.img.editor.core.iconpack.Effect
import ly.img.editor.core.iconpack.Filter
import ly.img.editor.core.iconpack.GroupEnter
import ly.img.editor.core.iconpack.IconPack
import ly.img.editor.core.iconpack.Keyboard
import ly.img.editor.core.iconpack.LayersOutline
import ly.img.editor.core.iconpack.Music
import ly.img.editor.core.iconpack.Rabbit
import ly.img.editor.core.iconpack.ReorderHorizontally
import ly.img.editor.core.iconpack.Repeat
import ly.img.editor.core.iconpack.Replace
import ly.img.editor.core.iconpack.SelectGroup
import ly.img.editor.core.iconpack.ShapeIcon
import ly.img.editor.core.iconpack.Split
import ly.img.editor.core.iconpack.TextOnPath
import ly.img.editor.core.iconpack.TextPresets
import ly.img.editor.core.iconpack.Transition
import ly.img.editor.core.iconpack.Typeface
import ly.img.editor.core.iconpack.VoiceoverAdd
import ly.img.editor.core.iconpack.VolumeHigh
import ly.img.editor.core.library.LibraryCategory
import ly.img.editor.core.library.LibraryContent
import ly.img.editor.core.library.data.AssetSourceType
import ly.img.editor.core.sheet.SheetType
import ly.img.editor.core.ui.EditorIcon
import ly.img.engine.BlockApi
import ly.img.engine.BlockEdit
import ly.img.engine.CMYKColor
import ly.img.engine.ColorSpace
import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockEvent
import ly.img.engine.DesignBlockType
import ly.img.engine.Engine
import ly.img.engine.EngineErrorCode
import ly.img.engine.EngineException
import ly.img.engine.FillType
import ly.img.engine.GradientColorStop
import ly.img.engine.GrayColor
import ly.img.engine.RGBAColor
import ly.img.engine.ShapeType
import ly.img.engine.SpotColor
import ly.img.engine.UnstableEngineApi
import java.text.BreakIterator
import kotlin.time.Duration.Companion.seconds

private const val KIND_STICKER = "sticker"
private const val KIND_ANIMATED_STICKER = "animatedSticker"
private const val KIND_VOICEOVER = "voiceover"
private const val VOLUME_SPEED_CUTOFF = 10f

private fun Selection.isAnyKindOfSticker(): Boolean = this.kind == KIND_STICKER || this.kind == KIND_ANIMATED_STICKER

private fun Selection.isNotAnyKindOfSticker() = !this.isAnyKindOfSticker()

private fun Engine.canShowTransition(outgoing: DesignBlock): Boolean {
    if (!block.isValid(outgoing)) return false

    val siblings = block.getParent(outgoing)
        ?.let(block::getChildren)
        ?.sortedBy(block::getTimeOffset)
        .orEmpty()
    val incoming = siblings.getOrNull(siblings.indexOf(outgoing) + 1) ?: return false
    val outgoingEnd = (block.getTimeOffset(outgoing) + block.getDuration(outgoing)).seconds
    val incomingStart = block.getTimeOffset(incoming).seconds
    return block.supportsTransition(outgoing) &&
        block.supportsTransition(incoming) &&
        incomingStart <= outgoingEnd + 0.001.seconds
}

/**
 * An extension function for checking whether the [designBlock] is a background track.
 * A background track is identified as a [DesignBlockType.Track] type that is also set as the page duration source.
 *
 * @return true if the [designBlock] is a background track.
 */
private fun Engine.isBackgroundTrack(designBlock: DesignBlock): Boolean {
    if (DesignBlockType.get(block.getType(designBlock)) != DesignBlockType.Track) {
        return false
    }
    return block.isPageDurationSource(designBlock)
}

/**
 * An extension function for checking whether the [selection] can be moved up/down.
 *
 * @param selection the selection that is queried.
 * @return true if the [selection] can be moved, false otherwise.
 */
private fun Engine.isMoveAllowed(selection: Selection): Boolean = block.isAllowedByScope(selection.designBlock, "layer/move") &&
    selection.parentDesignBlock?.let { !isBackgroundTrack(it) } ?: true

/**
 * Returns the block that exposes playback control for the given [designBlock].
 */
private fun Engine.getPlaybackControlBlock(designBlock: DesignBlock): DesignBlock? = when {
    block.supportsPlaybackControl(designBlock) -> designBlock
    block.supportsFill(designBlock) -> {
        val fill = block.getFill(designBlock)
        if (fill != null && block.supportsPlaybackControl(fill)) {
            fill
        } else {
            null
        }
    }
    else -> null
}

/**
 * How far from a caption's edges the playhead has to sit for a split to be offered.
 *
 * Kept equal to the timeline's `minCaptionClipDuration`, which this module cannot read: a split cuts on the
 * playhead, so this margin is exactly what stops either half coming out shorter than the timeline will let
 * the user grab back.
 */
private const val CAPTION_SPLIT_MARGIN_SECONDS = 0.1

/**
 * Whether [caption] can be divided where the playhead sits: the playhead has to be inside it, and the text has
 * to have somewhere to cut, since a caption divides its line as well as its time.
 */
private fun Engine.isCaptionSplittable(caption: DesignBlock): Boolean = runCatching {
    val page = scene.getCurrentPage() ?: return@runCatching false
    val playhead = block.getPlaybackTime(page)
    val start = block.getTimeOffset(caption)
    val duration = block.getDuration(caption)
    val isPlayheadInside = playhead > start + CAPTION_SPLIT_MARGIN_SECONDS &&
        playhead < start + duration - CAPTION_SPLIT_MARGIN_SECONDS
    isPlayheadInside && hasTwoCharacters(block.getString(caption, CAPTION_TEXT_PROPERTY))
}.getOrDefault(false)

/** Whether [text] holds the two user-perceived characters a split needs. A single emoji is two UTF-16 units but one. */
private fun hasTwoCharacters(text: String): Boolean {
    val characters = BreakIterator.getCharacterInstance().apply { setText(text) }
    characters.first()
    return characters.next() != BreakIterator.DONE && characters.next() != BreakIterator.DONE
}

/** The property holding a caption's text. Captions live in the `caption/` namespace, never `text/`. */
private const val CAPTION_TEXT_PROPERTY = "caption/text"

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberReorder].
 */
val InspectorBar.Button.Id.reorder by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.reorder")
}

/**
 * A composable helper function that creates and remembers an [Button] that
 * opens reorder sheet via [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberReorder(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.reorder }
        visible = {
            remember(this) {
                editorContext.selection.parentDesignBlock
                    ?.let { parent ->
                        editorContext.engine.isBackgroundTrack(parent) &&
                            editorContext.engine.block.getChildren(parent).size >= 2
                    } ?: false
            }
        }
        vectorIcon = { IconPack.ReorderHorizontally }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_reorder) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Reorder()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberAnimations].
 */
val InspectorBar.Button.Id.animations by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.animations")
}

/**
 * A helper function that returns an [Button] that opens animation sheet via [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberAnimations(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.animations }
        visible = {
            remember(this) {
                val selection = editorContext.selection
                selection.type != DesignBlockType.Page &&
                    selection.type != DesignBlockType.Audio &&
                    editorContext.engine.block.isAllowedByScope(selection.designBlock, "appearance/animation")
            }
        }
        vectorIcon = { IconPack.Animation }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_animations) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Animation()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberTransition].
 */
val InspectorBar.Button.Id.transition by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.transition")
}

/**
 * A helper function that returns a [Button] that opens the transition sheet for the selected design block.
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberTransition(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.transition }
        visible = {
            remember(this) {
                val engine = editorContext.engine
                val outgoing = editorContext.selection.designBlock
                engine.canShowTransition(outgoing)
            }
        }
        vectorIcon = { IconPack.Transition }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_transition) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Transition(editorContext.selection.designBlock)))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberAdjustments].
 */
val InspectorBar.Button.Id.adjustments by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.adjustments")
}

/**
 * A helper function that returns an [Button] that opens adjustments sheet via [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberAdjustments(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.adjustments }
        visible = {
            remember(this) {
                editorContext.selection.isNotAnyKindOfSticker() &&
                    (
                        editorContext.selection.type == DesignBlockType.Text ||
                            editorContext.selection.fillType == FillType.Image ||
                            editorContext.selection.fillType == FillType.Video
                    ) &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "appearance/adjustments")
            }
        }
        vectorIcon = { IconPack.Adjustments }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_adjustments) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Adjustments()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberFilter].
 */
val InspectorBar.Button.Id.filter by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.filter")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens filter sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberFilter(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.filter }
        visible = {
            remember(this) {
                editorContext.selection.isNotAnyKindOfSticker() &&
                    (
                        editorContext.selection.type == DesignBlockType.Text ||
                            editorContext.selection.fillType == FillType.Image ||
                            editorContext.selection.fillType == FillType.Video
                    ) &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "appearance/filter")
            }
        }
        vectorIcon = { IconPack.Filter }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_filter) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Filter()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberEffect].
 */
val InspectorBar.Button.Id.effect by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.effect")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens effect sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberEffect(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.effect }
        visible = {
            remember(this) {
                editorContext.selection.isNotAnyKindOfSticker() &&
                    (
                        editorContext.selection.type == DesignBlockType.Text ||
                            editorContext.selection.fillType == FillType.Image ||
                            editorContext.selection.fillType == FillType.Video
                    ) &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "appearance/effect")
            }
        }
        vectorIcon = { IconPack.Effect }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_effect) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Effect()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberBlur].
 */
val InspectorBar.Button.Id.blur by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.blur")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens blur sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberBlur(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.blur }
        visible = {
            remember(this) {
                editorContext.selection.isNotAnyKindOfSticker() &&
                    (
                        editorContext.selection.type == DesignBlockType.Text ||
                            editorContext.selection.fillType == FillType.Image ||
                            editorContext.selection.fillType == FillType.Video
                    ) &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "appearance/blur")
            }
        }
        vectorIcon = { IconPack.Blur }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_blur) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Blur()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberVolume].
 */
val InspectorBar.Button.Id.volume by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.volume")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens volume sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberVolume(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.volume }
        visible = {
            remember(this) {
                (editorContext.selection.type == DesignBlockType.Audio || editorContext.selection.fillType == FillType.Video) &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "fill/change")
            }
        }
        vectorIcon = { IconPack.VolumeHigh }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_volume) }
        enabled = {
            val selection = editorContext.selection
            if (selection.fillType != FillType.Video) {
                true
            } else {
                val playbackBlock = remember(this) {
                    editorContext.engine.getPlaybackControlBlock(selection.designBlock)
                }
                if (playbackBlock == null) {
                    true
                } else {
                    val initialSpeed = remember(selection.designBlock) {
                        editorContext.engine.block.getPlaybackSpeed(playbackBlock)
                    }
                    val speed by remember(selection.designBlock, playbackBlock) {
                        editorContext.engine.event.subscribe(listOf(playbackBlock))
                            .filter {
                                // Ignore updates if selection changed while flow is still active.
                                selection.designBlock == editorContext.engine.block.findAllSelected().firstOrNull()
                            }
                            .map { editorContext.engine.block.getPlaybackSpeed(playbackBlock) }
                            .onStart { emit(initialSpeed) }
                    }.collectAsState(initial = initialSpeed)
                    speed <= VOLUME_SPEED_CUTOFF
                }
            }
        }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Volume()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberClipSpeed].
 */
val InspectorBar.Button.Id.clipSpeed by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.clipSpeed")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens clip speed sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberClipSpeed(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.clipSpeed }
        visible = {
            remember(this) {
                val selection = editorContext.selection
                val designBlock = selection.designBlock
                val playbackBlock = editorContext.engine.getPlaybackControlBlock(designBlock)
                if (playbackBlock == null) {
                    false
                } else {
                    val isAudio = selection.type == DesignBlockType.Audio
                    val playbackFillType = editorContext.engine.block.getFillType(playbackBlock)
                    (isAudio || selection.fillType == FillType.Video || playbackFillType == FillType.Video) &&
                        editorContext.engine.block.isAllowedByScope(designBlock, "fill/change")
                }
            }
        }
        vectorIcon = { IconPack.Rabbit }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_clip_speed) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Speed()))
        }
        builder()
    }

/**
 * Whether the audio of [designBlock] can be separated. A video that has not loaded yet counts, because its audio
 * tracks are known only after loading.
 */
@OptIn(UnstableEngineApi::class)
private fun Engine.canSeparateAudio(designBlock: DesignBlock): Boolean = runCatching {
    if (DesignBlockType.get(block.getType(designBlock)) != DesignBlockType.Graphic ||
        block.getKind(designBlock) == KIND_ANIMATED_STICKER ||
        !block.isAllowedByScope(designBlock, "fill/change") ||
        block.getFillType(designBlock) != FillType.Video
    ) {
        return@runCatching false
    }
    val fill = block.getFill(designBlock) ?: return@runCatching false
    // Above 10x the video plays no audio, so it has no audio to separate.
    if (block.isForceMuted(fill)) return@runCatching false
    if (!block.isAVResourceLoaded(fill)) return@runCatching true
    block.getAudioTrackCountFromVideo(fill) > 0
}.getOrDefault(false)

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberSeparateAudio].
 */
val InspectorBar.Button.Id.separateAudio by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.separateAudio")
}

/**
 * A composable helper function that creates and remembers an [Button] that moves the audio of currently selected video
 * clip into new audio clips, one per audio track, and mutes the video clip via [EditorEvent.Selection.SeparateAudio].
 * The button is visible when the selected design block is a [DesignBlockType.Graphic] with a [FillType.Video] fill that
 * is not an animated sticker, its "fill/change" scope is allowed, and its video has audio, muted or not, and plays at 10x
 * or slower. A video that has not loaded yet counts as a video with audio, because its audio tracks are known only after
 * it loads.
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberSeparateAudio(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.separateAudio }
        visible = {
            val engine = editorContext.engine
            val designBlock = editorContext.selection.designBlock
            val initial = remember(designBlock) { engine.canSeparateAudio(designBlock) }
            // The speed belongs to the fill, so its events update the button too.
            val canSeparate by remember(designBlock) {
                engine.subscribeToBlockAndItsFill(designBlock)
                    .map { engine.canSeparateAudio(designBlock) }
                    .distinctUntilChanged()
            }.collectAsState(initial = initial)
            canSeparate
        }
        vectorIcon = { IconPack.Music }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_separate_audio) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Selection.SeparateAudio())
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberCrop].
 */
val InspectorBar.Button.Id.crop by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.crop")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens crop sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberCrop(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.crop }
        visible = {
            remember(this) {
                val designBlock = editorContext.selection.designBlock
                editorContext.selection.isNotAnyKindOfSticker() &&
                    (editorContext.selection.fillType == FillType.Image || editorContext.selection.fillType == FillType.Video) &&
                    editorContext.engine.block.supportsCrop(designBlock) &&
                    editorContext.engine.block.isAllowedByScope(designBlock, "layer/crop")
            }
        }
        vectorIcon = { IconPack.CropRotate }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_crop) }
        onClick = {
            val mode = if (editorContext.selection.type == DesignBlockType.Page) {
                SheetType.Crop.Mode.PageCrop
            } else {
                SheetType.Crop.Mode.Element
            }
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Crop(mode = mode)))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberDuplicate].
 */
val InspectorBar.Button.Id.duplicate by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.duplicate")
}

/**
 * A composable helper function that creates and remembers an [Button] that duplicates currently selected
 * design block via [EditorEvent.Selection.Duplicate].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberDuplicate(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.duplicate }
        visible = {
            remember(this) {
                editorContext.selection.type != DesignBlockType.Page &&
                    // A duplicate would land outside the caption track.
                    editorContext.selection.type != DesignBlockType.Caption &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "lifecycle/duplicate")
            }
        }
        vectorIcon = { IconPack.Duplicate }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_duplicate) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Selection.Duplicate())
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberLayer].
 */
val InspectorBar.Button.Id.layer by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.layer")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens layer sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberLayer(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.layer }
        visible = {
            remember(this) {
                val selection = editorContext.selection
                selection.type != DesignBlockType.Page &&
                    selection.type != DesignBlockType.Audio &&
                    // Layer order has no meaning inside a caption track.
                    selection.type != DesignBlockType.Caption &&
                    (
                        editorContext.engine.block.isAllowedByScope(selection.designBlock, "layer/blendMode") ||
                            editorContext.engine.block.isAllowedByScope(selection.designBlock, "layer/opacity") ||
                            editorContext.engine.block.isAllowedByScope(selection.designBlock, "lifecycle/duplicate") ||
                            editorContext.engine.block.isAllowedByScope(selection.designBlock, "lifecycle/destroy") ||
                            editorContext.engine.isMoveAllowed(selection)
                    )
            }
        }
        vectorIcon = { IconPack.LayersOutline }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_layer) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Layer()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberSplit].
 */
val InspectorBar.Button.Id.split by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.split")
}

/**
 * A composable helper function that creates and remembers an [Button] that splits currently selected
 * design block via [EditorEvent.Selection.Split].
 * The button is visible when the "lifecycle/duplicate" scope of the selected design block is allowed.
 * A caption is only enabled while the playhead sits inside it, since a caption divides where the playhead is.
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberSplit(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.split }
        visible = {
            remember(this) {
                editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "lifecycle/duplicate")
            }
        }
        vectorIcon = { IconPack.Split }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_split) }
        enabled = {
            val selection = editorContext.selection
            if (selection.type != DesignBlockType.Caption) {
                true
            } else {
                val engine = editorContext.engine
                val initial = remember(selection.designBlock) { engine.isCaptionSplittable(selection.designBlock) }
                // Only the derived boolean is observed, so playback republishes at most once per crossing.
                val splittable by remember(selection.designBlock) {
                    engine.event.subscribe()
                        .map { engine.isCaptionSplittable(selection.designBlock) }
                        .distinctUntilChanged()
                        .onStart { emit(initial) }
                }.collectAsState(initial = initial)
                splittable
            }
        }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Selection.Split())
        }
        builder()
    }

/**
 * An extension function for converting any [Engine] color into an Engine RGBA color.
 * While the CMYK profile loads, or when it cannot load, a CMYK color converts by the formula that the canvas draws with.
 * While the Gray profile loads, a Gray color converts to its tinted gray.
 * IMPORTANT! When modifying this function also modify similar function in EngineExt.kt of editor-core-ui.
 */
private fun ly.img.engine.Color.toRGBColor(engine: Engine): RGBAColor = this as? RGBAColor ?: try {
    engine.editor.convertColorToColorSpace(this, ColorSpace.SRGB) as RGBAColor
} catch (exception: EngineException) {
    if (exception.code !in CMYK_PROFILE_ERRORS) throw exception
    toUnmanagedRGBColor(engine)
}

/**
 * Converts a CMYK color, or a spot color with only a CMYK approximation, to sRGB by the formula that the canvas draws
 * with while the CMYK profile loads or after it failed to load. A Gray color draws its tinted gray as sRGB while the
 * Gray profile loads.
 * IMPORTANT! When modifying this function also modify similar function in EngineExt.kt of editor-core-ui.
 */
private fun ly.img.engine.Color.toUnmanagedRGBColor(engine: Engine): RGBAColor {
    if (this is GrayColor) {
        val gray = 1F - (1F - gray.coerceIn(0F, 1F)) * tint.coerceIn(0F, 1F)
        return ly.img.engine.Color.fromRGBA(r = gray, g = gray, b = gray)
    }
    val (cmyk, tint) = when (this) {
        is CMYKColor -> this to tint
        is SpotColor -> engine.editor.getSpotColorCMYK(name) to tint
        else -> error("Only a CMYK, a spot or a Gray color needs a color profile, got $this")
    }
    val ink = { component: Float -> component.coerceIn(0F, 1F) * tint.coerceIn(0F, 1F) }
    val key = 1F - ink(cmyk.k)
    return ly.img.engine.Color.fromRGBA(r = (1F - ink(cmyk.c)) * key, g = (1F - ink(cmyk.m)) * key, b = (1F - ink(cmyk.y)) * key)
}

// The codes of a conversion that fails only because the CMYK or Gray profile is loading or failed to load.
private val CMYK_PROFILE_ERRORS = setOf(EngineErrorCode.COLOR_PROFILE_NOT_LOADED, EngineErrorCode.COLOR_PROFILE_MISSING)

internal fun ly.img.engine.Color.toComposeColor(engine: Engine): Color {
    val rgbaEngineColor = toRGBColor(engine)
    return Color(
        red = rgbaEngineColor.r,
        green = rgbaEngineColor.g,
        blue = rgbaEngineColor.b,
        alpha = rgbaEngineColor.a,
    )
}

/**
 * An extension function that returns [FillType] of the design block.
 *
 * @param designBlock the design block that is queried.
 */
private fun BlockApi.getFillType(designBlock: DesignBlock): FillType? = if (!this.supportsFill(designBlock)) {
    null
} else {
    this.getFill(designBlock)?.let { FillType.get(this.getType(it)) }
}

/**
 * An extension function that returns the color stops of the gradient fill block [fill] in sRGB.
 *
 * @param fill the gradient fill block that is queried.
 */
private fun Engine.getSrgbGradientColorStops(fill: DesignBlock): List<GradientColorStop> =
    block.getGradientColorStops(fill, "fill/gradient/colors").map { stop ->
        GradientColorStop(stop.stop, stop.color.toRGBColor(this))
    }

/**
 * An extension function that returns [Fill] of the design block.
 *
 * @param designBlock the design block that is queried.
 */
internal fun Engine.getFill(designBlock: DesignBlock): Fill? = if (!block.supportsFill(designBlock)) {
    null
} else {
    when (block.getFillType(designBlock)) {
        FillType.Color -> {
            val type = DesignBlockType.getOrNull(block.getType(designBlock))
            val rgbaColor = if (type == DesignBlockType.Text || type == DesignBlockType.Caption) {
                block.getTextColors(designBlock).first()
            } else {
                block.getColor(designBlock, "fill/solid/color")
            }
            SolidFill(rgbaColor.toComposeColor(this))
        }

        FillType.LinearGradient, FillType.RadialGradient, FillType.ConicalGradient ->
            getGradientFill(block.getFill(designBlock)!!)

        // Image fill and Video fill are not supported yet
        else -> null
    }
}

/**
 * An extension function that returns the gradient that the fill block [fill] paints.
 *
 * @param fill the fill block that is queried.
 * @return the [GradientFill] of [fill], or null when [fill] is not a gradient fill.
 */
private fun Engine.getGradientFill(fill: DesignBlock): GradientFill? = when (FillType.getOrNull(block.getType(fill))) {
    FillType.LinearGradient -> LinearGradientFill(
        startPointX = block.getFloat(fill, "fill/gradient/linear/startPointX"),
        startPointY = block.getFloat(fill, "fill/gradient/linear/startPointY"),
        endPointX = block.getFloat(fill, "fill/gradient/linear/endPointX"),
        endPointY = block.getFloat(fill, "fill/gradient/linear/endPointY"),
        colorStops = getSrgbGradientColorStops(fill),
    )

    FillType.RadialGradient -> RadialGradientFill(
        centerX = block.getFloat(fill, "fill/gradient/radial/centerPointX"),
        centerY = block.getFloat(fill, "fill/gradient/radial/centerPointY"),
        radius = block.getFloat(fill, "fill/gradient/radial/radius"),
        colorStops = getSrgbGradientColorStops(fill),
    )

    FillType.ConicalGradient -> ConicalGradientFill(
        centerX = block.getFloat(fill, "fill/gradient/conical/centerPointX"),
        centerY = block.getFloat(fill, "fill/gradient/conical/centerPointY"),
        colorStops = getSrgbGradientColorStops(fill),
        gradientRotation = Math.toDegrees(block.getFloat(fill, "fill/gradient/conical/angle").toDouble()).toFloat(),
    )

    else -> null
}

/**
 * An extension function that tells whether a fill block can paint the stroke of the design block.
 * IMPORTANT! When modifying this function also modify similar function in EngineExt.kt.
 *
 * @param designBlock the design block that is queried.
 */
private fun BlockApi.canPaintStrokeWithFill(designBlock: DesignBlock): Boolean {
    if (!supportsStroke(designBlock) || isLineOrigin(designBlock)) return false
    val type = DesignBlockType.getOrNull(getType(designBlock))
    return type == DesignBlockType.Graphic || type == DesignBlockType.Page || type == DesignBlockType.Text
}

/**
 * An extension function that returns the fill block that paints the stroke of the design block.
 *
 * @param designBlock the design block that is queried.
 */
private fun BlockApi.getStrokeFillOrNull(designBlock: DesignBlock): DesignBlock? =
    if (canPaintStrokeWithFill(designBlock)) getStrokeFill(designBlock) else null

/**
 * An extension function that returns stroke color of the design block.
 *
 * @param designBlock the design block that is queried.
 */
internal fun Engine.getStrokeColor(designBlock: DesignBlock): Color? {
    if (!block.supportsStroke(designBlock)) return null
    return block.getColor(designBlock, "stroke/color").toComposeColor(this)
}

/**
 * An extension function that returns the single color of the stroke of the design block: the color of the first stop
 * when a gradient paints the stroke, otherwise its stroke color, which is the color of the first letter for a text. The
 * icon draws a linear or radial gradient stroke whole, and this color for every other stroke.
 *
 * @param designBlock the design block that is queried.
 * @param isTextLike whether the design block is a text or a caption, whose letters can hold their own stroke color.
 */
private fun Engine.getStrokeIconColor(
    designBlock: DesignBlock,
    isTextLike: Boolean,
): Color? {
    val firstStop = block.getStrokeFillOrNull(designBlock)
        ?.takeIf { FillType.getOrNull(block.getType(it)) in GRADIENT_FILL_TYPES }
        ?.let { block.getGradientColorStops(it, "fill/gradient/colors").firstOrNull() }
    val textColor = if (isTextLike) block.getTextStrokeColors(designBlock).firstOrNull() else null
    return (firstStop?.color ?: textColor)?.toComposeColor(this) ?: getStrokeColor(designBlock)
}

private val GRADIENT_FILL_TYPES = setOf(FillType.LinearGradient, FillType.RadialGradient, FillType.ConicalGradient)

/**
 * An extension function that constructs [EditorIcon.FillStroke] icon from [designBlock] based on
 * the engine state.
 *
 * @param designBlock the design block to construct the icon from.
 */
private fun Engine.getFillStrokeButtonIcon(designBlock: DesignBlock): EditorIcon.FillStroke {
    fun BlockApi.hasColorOrGradientFill(designBlock: DesignBlock): Boolean {
        val fillType = getFillType(designBlock)
        return fillType == FillType.Color ||
            fillType == FillType.LinearGradient ||
            fillType == FillType.RadialGradient ||
            fillType == FillType.ConicalGradient
    }

    val showStroke = block.supportsStroke(designBlock) && block.isAllowedByScope(designBlock, "stroke/change")
    // Line-origin graphics surface their colour through the stroke section, so the fill
    // button is hidden — but only when a stroke section is actually available, otherwise
    // the user would lose every colour control.
    val hideFillForLine = block.isLineOrigin(designBlock) && showStroke
    val showFill = block.supportsFill(designBlock) &&
        block.hasColorOrGradientFill(designBlock) &&
        !hideFillForLine &&
        block.isAllowedByScope(designBlock, "fill/change")
    val fillEnabled = showFill && block.isFillEnabled(designBlock)
    val type = DesignBlockType.getOrNull(block.getType(designBlock))
    val isTextLike = type == DesignBlockType.Text || type == DesignBlockType.Caption
    // A text draws its stroke only when every letter does, as the stroke sheet shows it. A letter can draw one while the
    // block's stroke is off.
    val strokeEnabled = showStroke &&
        if (isTextLike) {
            block.getTextStrokeEnabled(designBlock).ifEmpty { listOf(block.isStrokeEnabled(designBlock)) }.all { it }
        } else {
            block.isStrokeEnabled(designBlock)
        }
    return EditorIcon.FillStroke(
        showFill = showFill,
        showStroke = showStroke,
        // A text block can carry several colours across its runs; surface them all as a
        // multi-colour SolidFill so the swatch stacks them, matching the inline text swatch.
        fill = when {
            !fillEnabled -> null
            isTextLike ->
                runCatching { block.getTextColors(designBlock).map { it.toComposeColor(this) } }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { SolidFill(it) }
                    ?: getFill(designBlock)
            else -> getFill(designBlock)
        },
        stroke = if (strokeEnabled) getStrokeIconColor(designBlock, isTextLike) else null,
        strokeFill = if (strokeEnabled) block.getStrokeFillOrNull(designBlock)?.let { getGradientFill(it) } else null,
    )
}

/**
 * The events of [designBlock], of its fill and of the fill that paints its stroke, while [designBlock] is the selected
 * block. A colour and the gradient stops are properties of a fill block, so a subscription to [designBlock] alone does
 * not report them. A fill can be replaced, so the subscription restarts for every new fill. Each restart begins with an
 * emission, otherwise the event that replaced the fill is lost in the switch.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun Engine.subscribeToBlockAndItsFill(designBlock: DesignBlock): Flow<List<DesignBlockEvent>> {
    // When the design block is unselected/deleted, the lambdas are entered before the parent scope is updated.
    fun isSelected() = designBlock == block.findAllSelected().firstOrNull()
    return event.subscribe(listOf(designBlock))
        // The start emission passes the filter too, otherwise it reads a block that a delete removed before the
        // collection started, such as a cut right after the selection.
        .onStart { emit(emptyList()) }
        .filter { isSelected() }
        .map {
            listOfNotNull(
                designBlock,
                if (block.supportsFill(designBlock)) block.getFill(designBlock) else null,
                block.getStrokeFillOrNull(designBlock),
            )
        }
        .distinctUntilChanged()
        .flatMapLatest { blocks -> event.subscribe(blocks).onStart { emit(emptyList()) } }
        .filter { isSelected() }
}

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberFillStroke].
 */
val InspectorBar.Button.Id.fillStroke by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.fillStroke")
}

/**
 * Scope of the [InspectorBar.Button.rememberFillStroke] button in the inspector bar.
 *
 * @param parentScope the scope of the parent component.
 * @param fillStrokeIcon the icon state of the fill stroke button.
 */
@Stable
open class FillStrokeItemScope(
    parentScope: EditorScope,
    private val fillStrokeIcon: EditorIcon.FillStroke?,
) : InspectorBar.ItemScope(parentScope) {
    /**
     * The icon state of the fill stroke button. Used in the [InspectorBar.Button.rememberFillStroke]
     * button implementation.
     */
    val EditorContext.fillStrokeIcon: EditorIcon.FillStroke
        get() = requireNotNull(this@FillStrokeItemScope.fillStrokeIcon)
}

/**
 * Builder class for the [rememberFillStroke] button.
 */
@Stable
open class FillStrokeButtonBuilder : AbstractButtonBuilder<FillStrokeItemScope>() {
    /**
     * Scope of this component. Every new value will trigger recomposition of all [ScopedProperty]s
     * such as [visible], [enterTransition], [exitTransition] etc.
     * Consider using Compose [androidx.compose.runtime.State] objects in the lambdas for granular
     * recompositions over updating the scope, since scope change triggers full recomposition of the component.
     * Ideally, scope should be updated when the parent scope (scope of the parent component) is updated and when you want to
     * observe changes from the [Engine].
     * By default the value is updated whenever [ly.img.editor.core.component.data.EditorIcon.FillStroke]
     * visually changes for any selected design block.
     */
    override var scope: ScopedProperty<EditorScope, FillStrokeItemScope> = {
        (this as InspectorBar.Scope).run {
            val parentScope = rememberLastValue(this) {
                if (editorContext.safeSelection == null) lastValue else this@run
            }
            val initial = remember(parentScope) {
                editorContext.engine.getFillStrokeButtonIcon(editorContext.selection.designBlock)
            }
            val fillStrokeIcon by remember(parentScope) {
                val selection = parentScope.editorContext.selection
                editorContext.engine.subscribeToBlockAndItsFill(selection.designBlock)
                    .map { editorContext.engine.getFillStrokeButtonIcon(selection.designBlock) }
                    .onStart { emit(initial) }
            }.collectAsState(initial = initial)
            remember(parentScope, fillStrokeIcon) {
                FillStrokeItemScope(parentScope = parentScope, fillStrokeIcon = fillStrokeIcon)
            }
        }
    }
}

/**
 * A composable helper function that creates and remembers an [Button] that opens fill stroke sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberFillStroke(
    builder: AbstractButtonBuilder<FillStrokeItemScope>.() -> Unit = {},
): Button<FillStrokeItemScope> = Button.remember(::FillStrokeButtonBuilder) {
    id = { InspectorBar.Button.Id.fillStroke }
    visible = {
        remember(this) {
            val fillStrokeIcon = editorContext.fillStrokeIcon
            editorContext.selection.isNotAnyKindOfSticker() && (fillStrokeIcon.showFill || fillStrokeIcon.showStroke)
        }
    }
    icon = {
        val fillStrokeIcon = editorContext.fillStrokeIcon
        EditorIcon(fillStrokeIcon)
    }
    textString = {
        val fillStrokeIcon = editorContext.fillStrokeIcon
        val textResId = when {
            fillStrokeIcon.showFill && fillStrokeIcon.showStroke -> {
                R.string.ly_img_editor_inspector_bar_button_fill_and_stroke
            }
            fillStrokeIcon.showFill -> R.string.ly_img_editor_inspector_bar_button_fill
            else -> R.string.ly_img_editor_inspector_bar_button_stroke
        }
        stringResource(textResId)
    }
    onClick = {
        editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.FillStroke()))
    }
    builder()
}

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberMoveAsClip].
 */
val InspectorBar.Button.Id.moveAsClip by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.moveAsClip")
}

/**
 * A composable helper function that creates and remembers an [Button] that moves currently selected design block into
 * the background track as clip via [EditorEvent.Selection.MoveAsClip].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberMoveAsClip(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.moveAsClip }
        visible = {
            remember(this) {
                editorContext.selection.type != DesignBlockType.Audio &&
                    // A caption lives only on the caption track.
                    editorContext.selection.type != DesignBlockType.Caption &&
                    editorContext.selection.parentDesignBlock.let {
                        it != null && editorContext.engine.isBackgroundTrack(it).not()
                    } &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "layer/move")
            }
        }
        vectorIcon = { IconPack.AsClip }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_move_as_clip) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Selection.MoveAsClip())
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberMoveAsOverlay].
 */
val InspectorBar.Button.Id.moveAsOverlay by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.moveAsOverlay")
}

/**
 * A composable helper function that creates and remembers an [Button] that moves currently selected design block from
 * the background track to an overlay via [EditorEvent.Selection.MoveAsOverlay].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberMoveAsOverlay(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.moveAsOverlay }
        visible = {
            remember(this) {
                editorContext.selection.type != DesignBlockType.Audio &&
                    editorContext.selection.parentDesignBlock.let {
                        it != null && editorContext.engine.isBackgroundTrack(it)
                    } &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "layer/move")
            }
        }
        vectorIcon = { IconPack.AsOverlay }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_move_as_overlay) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Selection.MoveAsOverlay())
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberVoiceover].
 */
val InspectorBar.Button.Id.voiceover by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.voiceover")
}

/**
 * A helper function that returns an [InspectorBar.Button] that opens the voiceover recording sheet via
 * [EditorEvent.Sheet.Open].
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberVoiceover(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.voiceover }
        visible = {
            val selection = editorContext.selection

            fun Selection.isVoiceoverSelection(): Boolean = type == DesignBlockType.Audio && kind == KIND_VOICEOVER

            fun Selection.isReadyVoiceoverSelection(engine: Engine): Boolean = !isVoiceoverSelection() ||
                runCatching {
                    engine.block.getString(designBlock, "audio/fileURI")
                }.getOrDefault("").isNotBlank()

            val initialReadyState = remember(selection.designBlock) {
                selection.isReadyVoiceoverSelection(editorContext.engine)
            }
            val isReady by remember(selection.designBlock) {
                editorContext.engine.event.subscribe(listOf(selection.designBlock))
                    .filter { selection.designBlock == editorContext.engine.block.findAllSelected().firstOrNull() }
                    .map { selection.isReadyVoiceoverSelection(editorContext.engine) }
                    .onStart { emit(initialReadyState) }
                    .distinctUntilChanged()
            }.collectAsState(initial = initialReadyState)
            remember(selection, isReady) {
                selection.isVoiceoverSelection() && isReady
            }
        }
        vectorIcon = { IconPack.VoiceoverAdd }
        textString = { stringResource(R.string.ly_img_editor_sheet_voiceover_button_add_recording) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Voiceover()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberReplace].
 */
val InspectorBar.Button.Id.replace by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.replace")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens a library sheet via
 * [EditorEvent.Sheet.Open]. Selected asset will replace the content of the currently selected design block.
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberReplace(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.replace }
        visible = {
            remember(this) {
                val selection = editorContext.selection
                val isReplaceableAudio = selection.type == DesignBlockType.Audio && selection.kind != KIND_VOICEOVER
                val isReplaceableFill = (selection.type == DesignBlockType.Graphic || selection.type == DesignBlockType.Page) &&
                    (selection.fillType == FillType.Image || selection.fillType == FillType.Video)
                (isReplaceableAudio || isReplaceableFill) &&
                    selection.isNotAnyKindOfSticker() &&
                    editorContext.engine.block.isAllowedByScope(selection.designBlock, "fill/change")
            }
        }
        vectorIcon = { IconPack.Replace }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_replace) }
        onClick = {
            val assetLibrary = requireNotNull(editorContext.configuration.value?.assetLibrary)
            val libraryCategory = when (editorContext.selection.type) {
                DesignBlockType.Audio -> assetLibrary.audios
                DesignBlockType.Graphic -> {
                    when (editorContext.selection.kind) {
                        KIND_STICKER,
                        KIND_ANIMATED_STICKER,
                        -> assetLibrary.stickers

                        else -> when (editorContext.selection.fillType) {
                            FillType.Image -> assetLibrary.images
                            FillType.Video -> assetLibrary.videos
                            else -> {
                                error(
                                    "Unsupported fillType ${editorContext.selection.fillType} for replace inspector bar button.",
                                )
                            }
                        }
                    }
                }
                DesignBlockType.Page -> when (editorContext.selection.fillType) {
                    FillType.Image -> assetLibrary.images
                    FillType.Video -> assetLibrary.videos
                    else -> {
                        error(
                            "Unsupported fillType ${editorContext.selection.fillType} for replace inspector bar button.",
                        )
                    }
                }
                else -> error("Unsupported type ${editorContext.selection.type} for replace inspector bar button.")
            }()
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.LibraryReplace(libraryCategory = libraryCategory)))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberEnterGroup].
 */
val InspectorBar.Button.Id.enterGroup by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.enterGroup")
}

/**
 * A composable helper function that creates and remembers an [Button] that changes selection from the selected group
 * design block to a design block within that group via [EditorEvent.Selection.EnterGroup].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberEnterGroup(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.enterGroup }
        visible = {
            remember(this) {
                editorContext.selection.type == DesignBlockType.Group
            }
        }
        vectorIcon = { IconPack.GroupEnter }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_enter_group) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Selection.EnterGroup())
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberSelectGroup].
 */
val InspectorBar.Button.Id.selectGroup by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.selectGroup")
}

/**
 * A composable helper function that creates and remembers an [Button] that selects the group design block that
 * contains the currently selected design block via [EditorEvent.Selection.SelectGroup].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberSelectGroup(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.selectGroup }
        visible = {
            remember(this) {
                val parentDesignBlock = editorContext.selection.parentDesignBlock ?: return@remember false
                DesignBlockType.get(editorContext.engine.block.getType(parentDesignBlock)) == DesignBlockType.Group
            }
        }
        vectorIcon = { IconPack.SelectGroup }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_select_group) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Selection.SelectGroup())
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberDelete].
 */
val InspectorBar.Button.Id.delete by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.delete")
}

/**
 * A composable helper function that creates and remembers an [Button] that deletes currently selected
 * design block via [EditorEvent.Selection.Delete].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberDelete(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.delete }
        visible = {
            remember(this) {
                editorContext.selection.type != DesignBlockType.Page &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "lifecycle/destroy")
            }
        }
        vectorIcon = { IconPack.Delete }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_delete) }
        tint = { MaterialTheme.colorScheme.error }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Selection.Delete())
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberEditText].
 */
val InspectorBar.Button.Id.editText by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.editText")
}

/**
 * A composable helper function that creates and remembers an [Button] that enters text editing mode for the
 * selected design block via [EditorEvent.Selection.EnterTextEditMode].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberEditText(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.editText }
        visible = {
            remember(this) {
                editorContext.selection.type == DesignBlockType.Text &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "text/edit")
            }
        }
        vectorIcon = { IconPack.Keyboard }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_edit_text) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Selection.EnterTextEditMode())
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberFormatText].
 */
val InspectorBar.Button.Id.formatText by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.formatText")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens text formatting sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberFormatText(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.formatText }
        visible = {
            remember(this) {
                editorContext.selection.type.isTextLike &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "text/character")
            }
        }
        vectorIcon = { IconPack.Typeface }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_format_text) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.FormatText()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberTextPresets].
 */
val InspectorBar.Button.Id.textPresets by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.textPresets")
}

/**
 * The sections of the text style presets sheet. Text Combinations are excluded, as they are a group (a different block
 * type). The engine refuses a text path on a text chain frame, so a chain frame gets no Text Designs and no curved text.
 */
internal fun textPresetsSections(inTextChain: Boolean): List<LibraryContent.Section> = listOfNotNull(
    LibraryContent.plainTextFlatSection,
    LibraryContent.textStylesSection,
    LibraryContent.textDesignsSection.takeUnless { inTextChain },
    LibraryContent.curvedTextSection.takeUnless { inTextChain },
)

/**
 * Whether the text style presets sheet has a registered source to show. A text chain frame shows no Text Designs and no
 * curved text, so those sources alone do not count for it.
 */
internal fun hasTextPresetSources(
    registered: Collection<String>,
    inTextChain: Boolean,
): Boolean = AssetSourceType.TextPlain.sourceId in registered ||
    AssetSourceType.TextStyles.sourceId in registered ||
    (!inTextChain && AssetSourceType.TextDesigns.sourceId in registered) ||
    (!inTextChain && AssetSourceType.TextCurves.sourceId in registered)

private fun textPresetsCategory(inTextChain: Boolean) = LibraryCategory(
    tabTitleRes = R.string.ly_img_editor_inspector_bar_button_text_styles,
    tabSelectedIcon = IconPack.TextPresets,
    tabUnselectedIcon = IconPack.TextPresets,
    content = LibraryContent.Sections(
        titleRes = R.string.ly_img_editor_inspector_bar_button_text_styles,
        sections = textPresetsSections(inTextChain),
    ),
)

/**
 * A composable helper function that creates and remembers an [Button] that opens the text style
 * presets library sheet via [EditorEvent.Sheet.Open]. Selected preset is applied to the currently
 * selected text block via the engine asset replace path.
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberTextPresets(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.textPresets }
        visible = {
            remember(this) {
                editorContext.selection.type == DesignBlockType.Text &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "text/character") &&
                    hasTextPresetSources(
                        registered = editorContext.engine.asset.findAllSources(),
                        inTextChain = editorContext.engine.block.getLinkedTextBlocks(editorContext.selection.designBlock).size > 1,
                    )
            }
        }
        vectorIcon = { IconPack.TextPresets }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_text_styles) }
        onClick = {
            val inTextChain = editorContext.engine.block.getLinkedTextBlocks(editorContext.selection.designBlock).size > 1
            val category = textPresetsCategory(inTextChain)
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.LibraryReplace(libraryCategory = category)))
        }
        builder()
    }

private const val TEXT_DESIGN_PRESET = "text/designPreset"
private const val TEXT_DESIGN_SEED = "text/designSeed"
private const val TEXT_DESIGN_FIXED_ROWS = "cesdk/textDesign/fixedRows"

@OptIn(UnstableEngineApi::class)
private fun BlockApi.canGenerateTextVariation(designBlock: DesignBlock): Boolean = isValid(designBlock) &&
    isAllowedByScope(designBlock, "text/character") &&
    isAllowedByScope(designBlock, "text/edit") &&
    isAllowedByScope(designBlock, "layer/resize") &&
    !isTransformLocked(designBlock) &&
    findLockingVariableBinding(designBlock, BlockEdit.RESIZE_HEIGHT) == null &&
    !hasMetadata(designBlock, TEXT_DESIGN_FIXED_ROWS) &&
    !referencesAnyVariables(designBlock) &&
    getVariableBinding(designBlock, "text/fontSize") == null &&
    getVariableBinding(designBlock, "text/typeface") == null &&
    getVariableBinding(designBlock, TEXT_DESIGN_SEED) == null &&
    runCatching { getString(designBlock, TEXT_DESIGN_PRESET).isNotEmpty() }.getOrDefault(false)

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberNewTextVariation].
 */
val InspectorBar.Button.Id.newTextVariation by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.newTextVariation")
}

/**
 * Creates a button that advances the variation of the selected text design.
 *
 * The button is visible when the selected text design allows changes to its text and size.
 * The [builder] runs once and can override the default button properties.
 */
@Composable
fun InspectorBar.Button.rememberNewTextVariation(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.newTextVariation }
        visible = {
            val selection = editorContext.selection
            val designBlock = selection.designBlock
            val engine = editorContext.engine
            if (selection.type == DesignBlockType.Text) {
                val initial = remember(engine, designBlock) { engine.block.canGenerateTextVariation(designBlock) }
                val canGenerate by remember(engine, designBlock) {
                    engine.event.subscribe(listOf(designBlock))
                        .onStart { emit(emptyList()) }
                        .map { engine.block.canGenerateTextVariation(designBlock) }
                        .distinctUntilChanged()
                }.collectAsState(initial = initial)
                canGenerate
            } else {
                false
            }
        }
        vectorIcon = { IconPack.Repeat }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_new_text_variation) }
        onClick = {
            val designBlock = editorContext.selection.designBlock
            val engine = editorContext.engine
            if (engine.block.findAllSelected().singleOrNull() == designBlock && engine.block.canGenerateTextVariation(designBlock)) {
                val seed = engine.block.getInt(designBlock, TEXT_DESIGN_SEED)
                engine.block.setInt(designBlock, TEXT_DESIGN_SEED, if (seed == Int.MAX_VALUE) 1 else seed + 1)
                engine.editor.addUndoStep()
            }
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberTextOnPath].
 */
val InspectorBar.Button.Id.textOnPath by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.textOnPath")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens the text on path sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberTextOnPath(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.textOnPath }
        visible = {
            remember(this) {
                editorContext.selection.type == DesignBlockType.Text &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "text/character") &&
                    editorContext.engine.block.getLinkedTextBlocks(editorContext.selection.designBlock).size <= 1
            }
        }
        vectorIcon = { IconPack.TextOnPath }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_text_on_path) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.TextOnPath()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberShape].
 */
val InspectorBar.Button.Id.shape by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.shape")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens shape options sheet via
 * [EditorEvent.Sheet.Open]. The button is applicable for the following shape types:
 * [ShapeType.Star], [ShapeType.Polygon], [ShapeType.Rect].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberShape(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.shape }
        visible = {
            remember(this) {
                val selection = editorContext.selection
                val designBlock = selection.designBlock
                (selection.fillType != FillType.Image || selection.kind != KIND_STICKER) &&
                    (selection.fillType != FillType.Video || selection.kind != KIND_ANIMATED_STICKER) &&
                    editorContext.engine.block.isAllowedByScope(designBlock, "shape/change") &&
                    run {
                        val shapeType = if (editorContext.engine.block.supportsShape(designBlock)) {
                            editorContext.engine.block.getShape(designBlock)?.let { ShapeType.get(editorContext.engine.block.getType(it)) }
                        } else {
                            null
                        }
                        // Lines are intentionally excluded: their thickness is configured via the stroke section.
                        shapeType in arrayOf(ShapeType.Star, ShapeType.Polygon, ShapeType.Rect)
                    }
            }
        }
        vectorIcon = { IconPack.ShapeIcon }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_shape) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Shape()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberTextBackground].
 */
val InspectorBar.Button.Id.textBackground by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.textBackground")
}

/**
 * Scope of the [rememberTextBackground] button in the inspector bar.
 *
 * @param parentScope the scope of the parent component.
 * @param icon the icon state of the text background button.
 */
@Stable
open class TextBackgroundItemScope(
    parentScope: EditorScope,
    private val icon: EditorIcon,
) : InspectorBar.ItemScope(parentScope) {
    /**
     * The icon state of the text background button. Used in the [InspectorBar.Button.rememberTextBackground]
     * button implementation.
     */
    val EditorContext.icon: EditorIcon
        get() = this@TextBackgroundItemScope.icon
}

/**
 * Builder class for the [rememberTextBackground] button.
 */
@Stable
open class TextBackgroundButtonBuilder : AbstractButtonBuilder<TextBackgroundItemScope>() {
    /**
     * Scope of this component. Every new value will trigger recomposition of all [ScopedProperty]s
     * such as [visible], [enterTransition], [exitTransition] etc.
     * Consider using Compose [androidx.compose.runtime.State] objects in the lambdas for granular
     * recompositions over updating the scope, since scope change triggers full recomposition of the component.
     * Ideally, scope should be updated when the parent scope (scope of the parent component) is updated and when you want to
     * observe changes from the [Engine].
     * By default the value is updated whenever [ly.img.editor.core.component.data.EditorIcon]
     * visually changes for any selected design block.
     */
    override var scope: ScopedProperty<EditorScope, TextBackgroundItemScope> = {
        (this as InspectorBar.Scope).run {
            val parentScope = rememberLastValue(this) {
                if (editorContext.safeSelection == null) lastValue else this@run
            }

            fun getIcon(designBlock: DesignBlock): EditorIcon = runCatching {
                editorContext.engine.block.getBoolean(designBlock, "backgroundColor/enabled")
            }
                .getOrNull()
                ?.takeIf { it }
                ?.let { editorContext.engine.block.getColor(designBlock, "backgroundColor/color") }
                ?.toComposeColor(editorContext.engine)
                .let { EditorIcon.Colors(color = it) }

            val initial = remember(parentScope) {
                getIcon(designBlock = editorContext.selection.designBlock)
            }
            val editorIcon by remember(parentScope) {
                val selection = parentScope.editorContext.selection
                editorContext.engine.event.subscribe(listOf(selection.designBlock))
                    .filter {
                        // When the design block is unselected/deleted, this lambda is entered before parent scope is updated.
                        // We need to make sure that current component does not update if engine selection has changed.
                        selection.designBlock == editorContext.engine.block.findAllSelected().firstOrNull()
                    }
                    .map { getIcon(designBlock = selection.designBlock) }
                    .onStart { emit(initial) }
            }.collectAsState(initial = initial)
            remember(parentScope, editorIcon) {
                TextBackgroundItemScope(parentScope = parentScope, icon = editorIcon)
            }
        }
    }
}

/**
 * A composable helper function that creates and remembers an [Button] that opens text background options sheet via
 * [EditorEvent.Sheet.Open].
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberTextBackground(
    builder: AbstractButtonBuilder<TextBackgroundItemScope>.() -> Unit = {},
): Button<TextBackgroundItemScope> = Button.remember(::TextBackgroundButtonBuilder) {
    id = { InspectorBar.Button.Id.textBackground }
    visible = {
        remember(this) {
            editorContext.selection.type.isTextLike &&
                editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "text/character")
        }
    }
    icon = {
        val editorIcon = editorContext.icon
        EditorIcon(icon = editorIcon)
    }
    textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_text_background) }
    onClick = {
        editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.TextBackground()))
    }
    builder()
}

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberTextHighlight].
 */
val InspectorBar.Button.Id.textHighlight by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.textHighlight")
}

/**
 * Scope of the [rememberTextHighlight] button in the inspector bar.
 *
 * @param parentScope the scope of the parent component.
 * @param icon the icon state of the text highlight button.
 */
@Stable
open class TextHighlightItemScope(
    parentScope: EditorScope,
    private val icon: EditorIcon,
) : InspectorBar.ItemScope(parentScope) {
    /**
     * The icon state of the text highlight button. Used in the [InspectorBar.Button.rememberTextHighlight]
     * button implementation.
     */
    val EditorContext.icon: EditorIcon
        get() = this@TextHighlightItemScope.icon
}

/**
 * An extension function that constructs the icon of the text highlight button: a swatch of the highlight colors of
 * the text of [designBlock], or no color unless every character has its highlight on.
 *
 * @param designBlock the text or caption block to construct the icon from.
 */
private fun Engine.getTextHighlightButtonIcon(designBlock: DesignBlock): EditorIcon.FillStroke {
    val colors = runCatching {
        if (block.getTextBackgroundColorEnabled(designBlock) == listOf(true)) {
            block.getTextBackgroundColors(designBlock).map { it.toComposeColor(this) }
        } else {
            emptyList()
        }
    }.getOrDefault(emptyList())
    return EditorIcon.FillStroke(
        showFill = true,
        showStroke = false,
        fill = colors.takeIf { it.isNotEmpty() }?.let { SolidFill(it) },
        stroke = null,
    )
}

@Stable
private class TextHighlightButtonBuilder : AbstractButtonBuilder<TextHighlightItemScope>() {
    override var scope: ScopedProperty<EditorScope, TextHighlightItemScope> = {
        (this as InspectorBar.Scope).run {
            val parentScope = rememberLastValue(this) {
                if (editorContext.safeSelection == null) lastValue else this@run
            }
            val initial = remember(parentScope) {
                editorContext.engine.getTextHighlightButtonIcon(editorContext.selection.designBlock)
            }
            val editorIcon by remember(parentScope) {
                val selection = parentScope.editorContext.selection
                editorContext.engine.event.subscribe(listOf(selection.designBlock))
                    .filter { selection.designBlock == editorContext.engine.block.findAllSelected().firstOrNull() }
                    .map { editorContext.engine.getTextHighlightButtonIcon(selection.designBlock) }
                    .onStart { emit(initial) }
            }.collectAsState(initial = initial)
            remember(parentScope, editorIcon) {
                TextHighlightItemScope(parentScope = parentScope, icon = editorIcon)
            }
        }
    }
}

/**
 * A composable helper function that creates and remembers an [Button] that opens text highlight sheet via
 * [EditorEvent.Sheet.Open]. Outside text editing, the sheet highlights the whole text of the selected block.
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberTextHighlight(
    builder: AbstractButtonBuilder<TextHighlightItemScope>.() -> Unit = {},
): Button<TextHighlightItemScope> = Button.remember(::TextHighlightButtonBuilder) {
    id = { InspectorBar.Button.Id.textHighlight }
    visible = {
        remember(this) {
            editorContext.selection.type.isTextLike &&
                editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "fill/change")
        }
    }
    icon = {
        val editorIcon = editorContext.icon
        EditorIcon(icon = editorIcon)
    }
    textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_text_highlight) }
    onClick = {
        editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.TextHighlight()))
    }
    builder()
}

/** Whether blocks of this type keep their text properties in a text namespace, and so share its surfaces. */
private val DesignBlockType.isTextLike: Boolean
    get() = this == DesignBlockType.Text || this == DesignBlockType.Caption

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberEditCaptions].
 */
val InspectorBar.Button.Id.editCaptions by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.editCaptions")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens the captions sheet via
 * [EditorEvent.Sheet.Open], with the selected caption revealed in the list.
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberEditCaptions(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.editCaptions }
        visible = {
            remember(this) {
                editorContext.selection.type == DesignBlockType.Caption &&
                    editorContext.engine.block.isAllowedByScope(editorContext.selection.designBlock, "text/edit")
            }
        }
        vectorIcon = { IconPack.Captions }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_edit_captions) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.Captions()))
        }
        builder()
    }

/**
 * The id of the inspector bar button returned by [InspectorBar.Button.rememberCaptionStyle].
 */
val InspectorBar.Button.Id.captionStyle by unsafeLazy {
    EditorComponentId("ly.img.component.inspectorBar.button.captionStyle")
}

/**
 * A composable helper function that creates and remembers an [Button] that opens the caption style preset
 * grid via [EditorEvent.Sheet.Open]. A preset is applied to the selected caption and the engine syncs the
 * style across every caption on its track. Hidden when [AssetSourceType.CaptionPresets] is not registered.
 * Note that [builder] lambda runs only once, therefore you should not have builder property reassignments based on conditions.
 * Check [ly.img.editor.core.configuration.EditorConfiguration.Companion.remember] for more details on this pattern.
 *
 * @param builder the builder lambda to override the default builder.
 * @return a button that will be displayed in the inspector bar.
 */
@Composable
fun InspectorBar.Button.rememberCaptionStyle(builder: InspectorBar.ButtonBuilder.() -> Unit = {}): Button<InspectorBar.ItemScope> =
    InspectorBar.Button.remember {
        id = { InspectorBar.Button.Id.captionStyle }
        visible = {
            remember(this) {
                editorContext.selection.type == DesignBlockType.Caption &&
                    AssetSourceType.CaptionPresets.sourceId in editorContext.engine.asset.findAllSources()
            }
        }
        vectorIcon = { IconPack.TextPresets }
        textString = { stringResource(R.string.ly_img_editor_inspector_bar_button_caption_style) }
        onClick = {
            editorContext.eventHandler.send(EditorEvent.Sheet.Open(SheetType.CaptionStyle()))
        }
        builder()
    }
