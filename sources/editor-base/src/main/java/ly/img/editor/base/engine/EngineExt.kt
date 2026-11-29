package ly.img.editor.base.engine

import androidx.compose.ui.graphics.Color
import ly.img.editor.core.component.data.Insets
import ly.img.editor.core.ui.engine.Scope
import ly.img.editor.core.ui.engine.dpToCanvasUnit
import ly.img.editor.core.ui.engine.getCamera
import ly.img.editor.core.ui.engine.getPage
import ly.img.editor.core.ui.engine.isCaptionTrack
import ly.img.editor.core.ui.engine.overrideAndRestore
import ly.img.engine.BlockApi
import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockType
import ly.img.engine.Engine
import ly.img.engine.PositionMode
import ly.img.engine.SceneAutoLayoutDirection

fun Engine.setClearColor(color: Color) {
    editor.setSettingColor("clearColor", color.toEngineColor())
}

fun Engine.resetHistory() {
    val oldHistory = editor.getActiveHistory()
    val newHistory = editor.createHistory()
    editor.setActiveHistory(newHistory)
    editor.destroyHistory(oldHistory)
    editor.addUndoStep()
}

fun Engine.isPlaceholder(designBlock: DesignBlock): Boolean {
    if (!block.supportsPlaceholderControls(designBlock)) return false
    val isPlaceholderEnabled = block.isPlaceholderEnabled(designBlock)
    val showsPlaceholderButton = block.isPlaceholderControlsButtonEnabled(designBlock)
    val showsPlaceholderOverlay = block.isPlaceholderControlsOverlayEnabled(designBlock)
    return isPlaceholderEnabled && (showsPlaceholderButton || showsPlaceholderOverlay)
}

fun Engine.canBringForward(designBlock: DesignBlock): Boolean {
    val parent = block.getParent(designBlock) ?: return false
    if (block.getType(parent) == DesignBlockType.Track.key) {
        val trackChildren = block.getChildren(parent)
        if (trackChildren.size > 1) return true
        return canBringForward(parent)
    }
    val children = getReorderableChildren(parent, designBlock)
    return children.last() != designBlock
}

fun Engine.canSendBackward(designBlock: DesignBlock): Boolean {
    val parent = block.getParent(designBlock) ?: return false
    if (block.getType(parent) == DesignBlockType.Track.key) {
        val trackChildren = block.getChildren(parent)
        if (trackChildren.size > 1) return true
        return canSendBackward(parent)
    }
    val children = getReorderableChildren(parent, designBlock)
    return children.first() != designBlock
}

/**
 * Get all reorderable children for a given parent and contained child.
 * This method filters out children that are not reorderable with the given child.
 *
 * The caption track reorders against nothing: captions draw above the whole page whatever the track order is, and
 * the track itself is not always-on-top, so cutouts still outrank it.
 */
private fun Engine.getReorderableChildren(
    parent: DesignBlock,
    child: DesignBlock,
): List<DesignBlock> {
    val childIsAlwaysOnTop = block.isAlwaysOnTop(child)
    val childIsAlwaysOnBottom = block.isAlwaysOnBottom(child)
    val childContainsAudio = block.containsAudio(child)
    val childIsCaptionTrack = block.isCaptionTrack(child)

    val children = block.getChildren(parent)

    return children.filter { childToCompare ->
        val matchingIsAlwaysOnTop = childIsAlwaysOnTop == block.isAlwaysOnTop(childToCompare)
        val matchingIsAlwaysOnBottom = childIsAlwaysOnBottom == block.isAlwaysOnBottom(childToCompare)
        val matchingType = block.containsAudio(childToCompare) == childContainsAudio
        val matchingIsCaptionTrack = childIsCaptionTrack == block.isCaptionTrack(childToCompare)
        matchingIsAlwaysOnTop && matchingIsAlwaysOnBottom && matchingType && matchingIsCaptionTrack
    }
}

fun Engine.duplicate(designBlock: DesignBlock) {
    val duplicateBlock = block.duplicate(designBlock)
    placeAudioCopyAboveTheOriginal(original = designBlock, copy = duplicateBlock)
    if (!block.isTransformLocked(designBlock)) {
        val positionModeX = block.getPositionXMode(designBlock)
        val positionModeY = block.getPositionYMode(designBlock)
        overrideAndRestore(designBlock, Scope.LayerMove) {
            block.setPositionXMode(it, PositionMode.ABSOLUTE)
            val x = block.getPositionX(it)
            block.setPositionYMode(it, PositionMode.ABSOLUTE)
            val y = block.getPositionY(it)
            block.setPositionXMode(duplicateBlock, PositionMode.ABSOLUTE)
            block.setPositionX(duplicateBlock, x + 5)
            block.setPositionYMode(duplicateBlock, PositionMode.ABSOLUTE)
            block.setPositionY(duplicateBlock, y - 5)

            // Restore values
            block.setPositionXMode(it, positionModeX)
            block.setPositionYMode(it, positionModeY)
        }
    }
    block.setSelected(designBlock, false)
    block.setSelected(duplicateBlock, true)
    editor.addUndoStep()
}

/**
 * The timeline shows the audio rows in the order of the page children, the first one on top, so a copy of an audio
 * clip moves in front of the original to show directly above it. The engine places the copy after the original.
 * Audio inside a track stays there: a track holds its clips in one row.
 */
private fun Engine.placeAudioCopyAboveTheOriginal(
    original: DesignBlock,
    copy: DesignBlock,
) {
    if (block.getType(original) != DesignBlockType.Audio.key) return
    val parent = block.getParent(original) ?: return
    if (block.getType(parent) != DesignBlockType.Page.key) return
    block.insertChild(parent, copy, block.getChildren(parent).indexOf(original))
}

fun Engine.delete(designBlock: DesignBlock) {
    block.destroy(designBlock)
    editor.addUndoStep()
}

/**
 * An extension function for checking whether the [designBlock] can be moved up/down.
 * IMPORTANT! When modifying this function also modify similar function in InspectorBarExt.kt.
 *
 * @return true if the [designBlock] can be moved, false otherwise.
 */
fun Engine.isMoveAllowed(designBlock: DesignBlock): Boolean = block.isAllowedByScope(designBlock, Scope.LayerMove) &&
    !block.isParentBackgroundTrack(designBlock)

/**
 * An extension function for checking whether the [designBlock] can be duplicated.
 * IMPORTANT! When modifying this function also modify similar function in InspectorBarExt.kt.
 *
 * @return true if the [designBlock] can be duplicated, false otherwise.
 */
fun Engine.isDuplicateAllowed(designBlock: DesignBlock): Boolean = block.isAllowedByScope(designBlock, Scope.LifecycleDuplicate)

/**
 * An extension function for checking whether the [designBlock] can be deleted.
 * IMPORTANT! When modifying this function also modify similar function in InspectorBarExt.kt.
 *
 * @return true if the [designBlock] can be deleted, false otherwise.
 */
fun Engine.isDeleteAllowed(designBlock: DesignBlock): Boolean = block.isAllowedByScope(designBlock, Scope.LifecycleDestroy)

fun Engine.zoomToPage(
    pageIndex: Int,
    insets: Insets,
) {
    scene.immediateZoomToBlock(
        block = getPage(pageIndex),
        paddingLeft = insets.left.value,
        paddingTop = insets.top.value,
        paddingRight = insets.right.value,
        paddingBottom = insets.bottom.value,
        forceUpdate = true,
    )
}

fun Engine.zoomToSelectedText(
    insets: Insets,
    canvasHeight: Float,
) {
    val paddingTop = insets.top.value
    val paddingBottom = insets.bottom.value

    val overlapTop = 50
    val overlapBottom = 50

    block.findAllSelected().singleOrNull() ?: return
    val pixelRatio = block.getFloat(getCamera(), "camera/pixelRatio")
    val cursorPosY = editor.getTextCursorPositionInScreenSpaceY() / pixelRatio
    // The first cursorPosY is 0 if no cursor has been layout yet. Then we ignore zoom commands.
    if (cursorPosY == 0f) return
    val visiblePageAreaY = canvasHeight - overlapBottom - paddingBottom
    val visiblePageAreaYCanvas = dpToCanvasUnit(visiblePageAreaY)
    val cursorPosYCanvas = dpToCanvasUnit(cursorPosY)
    val cameraPosY = block.getPositionY(getCamera())
    val newCameraPosY = cursorPosYCanvas + cameraPosY - visiblePageAreaYCanvas

    if (cursorPosY > visiblePageAreaY || cursorPosY < (overlapTop + paddingTop)) {
        overrideAndRestore(getCamera(), Scope.LayerMove) {
            block.setPositionY(getCamera(), newCameraPosY)
        }
    }
}

fun Engine.showPage(index: Int) {
    scene.get()?.takeIf { scene.getAutoLayout(it) != null }?.let {
        scene.setAutoLayout(it, SceneAutoLayoutDirection.DEPTH)
    }
    scene.getPages().forEachIndexed { idx, page ->
        overrideAndRestore(page, Scope.LayerVisibility) {
            block.setVisible(block = it, visible = idx == index)
        }
    }
}

/**
 * Returns the block that exposes playback control for the given [designBlock].
 */
fun BlockApi.getPlaybackControlBlock(designBlock: DesignBlock): DesignBlock? = when {
    supportsPlaybackControl(designBlock) -> designBlock
    supportsFill(designBlock) -> {
        val fill = getFill(designBlock)
        if (fill != null && supportsPlaybackControl(fill)) {
            fill
        } else {
            null
        }
    }
    else -> null
}

private const val PLAYBACK_REVERSED = "playback/reversed"

/**
 * Whether [playbackBlock] plays its trimmed range backwards, or null when its medium has no direction. Video fills, GIF,
 * APNG and Lottie included, and audio blocks have one; a page has playback control but no direction.
 */
internal fun BlockApi.getPlaybackReversed(playbackBlock: DesignBlock): Boolean? =
    if (PLAYBACK_REVERSED in findAllProperties(playbackBlock)) {
        getBoolean(playbackBlock, PLAYBACK_REVERSED)
    } else {
        null
    }

internal fun BlockApi.setPlaybackReversed(
    playbackBlock: DesignBlock,
    reversed: Boolean,
) = setBoolean(playbackBlock, PLAYBACK_REVERSED, reversed)

/**
 * @return the duration of [designBlock] at 1x, in seconds. A speed change sets the duration to the trim length of
 * [playbackBlock] divided by the speed, and a scene can save a shorter duration, so the trim length decides once the
 * resource has loaded.
 */
fun BlockApi.getFullSpeedDuration(
    designBlock: DesignBlock,
    playbackBlock: DesignBlock,
): Double {
    val duration = if (supportsTrim(playbackBlock) && isAVResourceLoaded(playbackBlock)) {
        getTrimLength(playbackBlock)
    } else {
        getDuration(designBlock)
    }
    return duration * getPlaybackSpeed(playbackBlock)
}
