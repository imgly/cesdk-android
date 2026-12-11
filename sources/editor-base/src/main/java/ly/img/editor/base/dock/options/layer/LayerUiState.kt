package ly.img.editor.base.dock.options.layer

import androidx.annotation.StringRes
import ly.img.editor.base.engine.canBringForward
import ly.img.editor.base.engine.canSendBackward
import ly.img.editor.base.engine.editedBlocks
import ly.img.editor.base.engine.isDeleteAllowed
import ly.img.editor.base.engine.isDuplicateAllowed
import ly.img.editor.base.engine.isMoveAllowed
import ly.img.editor.base.engine.sharedValue
import ly.img.editor.core.R
import ly.img.editor.core.ui.engine.Scope
import ly.img.engine.DesignBlock
import ly.img.engine.Engine

data class LayerUiState(
    val opacity: Float? = null,
    @StringRes val blendMode: Int? = null,
    val isMoveAllowed: Boolean,
    val isDuplicateAllowed: Boolean,
    val isDeleteAllowed: Boolean,
    val canBringForward: Boolean,
    val canSendBackward: Boolean,
) {
    /**
     * Whether the edited blocks hold different opacities. Kept out of the constructor so the public class keeps its
     * shape, so [equals] and [copy] ignore it: a new state for a changed selection must come from [createLayerUiState].
     */
    internal var isOpacityMixed: Boolean = false
        private set

    internal constructor(state: LayerUiState, isOpacityMixed: Boolean) : this(
        opacity = state.opacity,
        blendMode = state.blendMode,
        isMoveAllowed = state.isMoveAllowed,
        isDuplicateAllowed = state.isDuplicateAllowed,
        isDeleteAllowed = state.isDeleteAllowed,
        canBringForward = state.canBringForward,
        canSendBackward = state.canSendBackward,
    ) {
        this.isOpacityMixed = isOpacityMixed
    }
}

/**
 * The layer sheet of [designBlock]. With several blocks selected, opacity and blend mode come from [editedBlocks]: each
 * shows only when every block has it and its scope allows it, so the list call takes every block, and the value is
 * the shared one or Mixed.
 */
internal fun createLayerUiState(
    designBlock: DesignBlock,
    engine: Engine,
    editedBlocks: List<DesignBlock> = engine.editedBlocks().ifEmpty { listOf(designBlock) },
): LayerUiState {
    val isSingle = editedBlocks.size < 2
    val opacities = if (editedBlocks.all {
            engine.block.isAllowedByScope(it, Scope.LayerOpacity) && engine.block.supportsOpacity(it)
        }
    ) {
        editedBlocks.map(engine.block::getOpacity)
    } else {
        emptyList()
    }
    val blendModes = if (editedBlocks.all {
            engine.block.isAllowedByScope(it, Scope.LayerBlendMode) && engine.block.supportsBlendMode(it)
        }
    ) {
        editedBlocks.map(engine.block::getBlendMode)
    } else {
        emptyList()
    }
    val state = LayerUiState(
        opacity = sharedValue(opacities) ?: opacities.firstOrNull(),
        blendMode = when {
            blendModes.isEmpty() -> null
            else -> sharedValue(blendModes)?.let(::getBlendModeStringResource) ?: R.string.ly_img_editor_sheet_layer_label_mixed
        },
        // These actions change the first block only, so several blocks hide them.
        isMoveAllowed = isSingle && engine.isMoveAllowed(designBlock),
        isDuplicateAllowed = isSingle && engine.isDuplicateAllowed(designBlock),
        isDeleteAllowed = isSingle && engine.isDeleteAllowed(designBlock),
        canBringForward = isSingle && engine.canBringForward(designBlock),
        canSendBackward = isSingle && engine.canSendBackward(designBlock),
    )
    return LayerUiState(state, isOpacityMixed = opacities.isNotEmpty() && sharedValue(opacities) == null)
}
