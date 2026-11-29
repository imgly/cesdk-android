package ly.img.editor.base.timeline.dragdrop

import androidx.compose.ui.geometry.Rect
import ly.img.editor.base.timeline.clip.Clip
import ly.img.editor.base.timeline.clip.ClipType
import ly.img.editor.base.timeline.track.Track
import ly.img.engine.DesignBlock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * A clip of [duration] seconds from [start] seconds.
 */
internal fun clip(
    id: Int,
    start: Double,
    duration: Double = 5.0,
    type: ClipType = ClipType.Video,
    inBackground: Boolean = false,
) = Clip(
    id = id,
    clipType = type,
    timeOffset = start.seconds,
    duration = duration.seconds,
    isInBackgroundTrack = inBackground,
)

internal fun foregroundTrack(
    engineTrackId: Int,
    vararg clips: Clip,
) = Track.engine(engineTrackId = engineTrackId).also { it.clips.addAll(clips) }

internal fun backgroundTrack(vararg clips: Clip) = Track.background().also { it.clips.addAll(clips) }

/**
 * The frame of a track row between [top] and [bottom], at [tracksIndex] in the data source's foreground tracks.
 */
internal fun candidate(
    track: Track,
    tracksIndex: Int,
    top: Float,
    bottom: Float,
) = DropCandidate(track = track, tracksIndex = tracksIndex, frame = Rect(0f, top, 1000f, bottom))

internal val BACKGROUND_FRAME = Rect(0f, 300f, 1000f, 360f)

/**
 * Where [dragged] lands in [target] and which clips of [target] shift, for a pointer at [pointerTime] seconds and a
 * dragged clip drawn from [desiredStart] seconds. This calls the steps of [recomputeDragPreview] for an existing
 * track, which reads its frames and pointer from the composition.
 *
 * @return the slot, or `null` for a rejected drop, and the new start of each shifted clip.
 */
internal fun dropInto(
    target: Track,
    dragged: Clip,
    desiredStart: Double,
    pointerTime: Double = desiredStart,
    fromBackground: Boolean = dragged.isInBackgroundTrack,
): Pair<DropSlot?, Map<DesignBlock, Duration>> {
    val siblings = sortedSiblings(target, dragged.id)
    val isBackgroundTarget = target.id == Track.background().id
    val slot = computeExistingTrackDropSlot(
        sortedSiblings = siblings,
        pointerTime = pointerTime.seconds,
        desiredStart = desiredStart.seconds,
        dragged = dragged,
        isBackgroundTarget = isBackgroundTarget,
        isBackgroundSource = fromBackground,
    ) ?: return null to emptyMap()
    return slot to computeExistingTrackDropCascade(siblings, slot, isBackgroundTarget)
}

/**
 * The drop candidates that the drag store offers for [dragged], with each of [tracks] in a row 40 px high and 10 px
 * below the row before it, and no published viewport.
 */
internal fun candidatesFor(
    tracks: List<Track>,
    dragged: Clip,
): List<DropCandidate> = dropCandidatesSortedByY(
    tracks = tracks,
    trackFrames = tracks.withIndex().associate { (index, track) -> track.id to Rect(0f, index * 50f, 1000f, index * 50f + 40f) },
    viewport = Rect.Zero,
    draggedClip = dragged,
)
