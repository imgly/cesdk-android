package ly.img.editor.base.dock.options.speed

import ly.img.editor.base.engine.getFullSpeedDuration
import ly.img.editor.base.engine.getPlaybackControlBlock
import ly.img.editor.base.engine.getPlaybackReversed
import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockType
import ly.img.engine.Engine

data class SpeedUiState(
    val speed: Float,
    val durationSeconds: Double?,
    val maxSpeed: Float,
    /** The duration at 1x, which the duration bounds and the speed for a new duration follow from. */
    val fullSpeedDurationSeconds: Double?,
    /** Whether the clip plays backwards, or null when its medium has no direction, which hides the Reverse row. */
    val isReversed: Boolean? = null,
) {
    companion object Factory {
        fun create(
            designBlock: DesignBlock,
            engine: Engine,
        ): SpeedUiState {
            val isAudio = DesignBlockType.get(engine.block.getType(designBlock)) == DesignBlockType.Audio
            val maxSpeed = if (isAudio) MAX_AUDIO_SPEED else MAX_VIDEO_SPEED
            val playbackBlock =
                requireNotNull(engine.block.getPlaybackControlBlock(designBlock)) {
                    "Playback control block missing for speed UI."
                }
            val supportsDuration = engine.block.supportsDuration(designBlock)
            return SpeedUiState(
                speed = engine.block.getPlaybackSpeed(playbackBlock),
                durationSeconds = if (supportsDuration) engine.block.getDuration(designBlock) else null,
                maxSpeed = maxSpeed,
                isReversed = engine.block.getPlaybackReversed(playbackBlock),
                fullSpeedDurationSeconds =
                    if (supportsDuration) engine.block.getFullSpeedDuration(designBlock, playbackBlock) else null,
            )
        }
    }
}

private const val MAX_AUDIO_SPEED = 10f
private const val MAX_VIDEO_SPEED = 10f
