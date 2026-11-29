package ly.img.editor.base.timeline.state

import kotlinx.coroutines.flow.firstOrNull
import ly.img.editor.base.timeline.clip.Clip
import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockType
import ly.img.engine.Engine
import ly.img.engine.HistoryUpdate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Duration.Companion.seconds

internal fun Engine.canShowTransition(
    outgoing: DesignBlock,
    incoming: DesignBlock,
    outgoingEnd: Duration,
    incomingStart: Duration,
): Boolean = block.supportsTransition(outgoing) &&
    block.supportsTransition(incoming) &&
    clipsMeet(start = incomingStart, end = outgoingEnd)

/** Whether a clip that starts at [start] meets or overlaps a clip that ends at [end]. */
private fun clipsMeet(
    start: Duration,
    end: Duration,
): Boolean = start <= end + 0.001.seconds

internal fun Engine.transitionIncomingClip(outgoing: DesignBlock): DesignBlock? {
    if (!block.isValid(outgoing)) return null

    val siblings = block.getParent(outgoing)
        ?.let(block::getChildren)
        ?.sortedBy(block::getTimeOffset)
        .orEmpty()
    val incoming = siblings.getOrNull(siblings.indexOf(outgoing) + 1) ?: return null
    return incoming.takeIf {
        canShowTransition(
            outgoing = outgoing,
            incoming = incoming,
            outgoingEnd = (block.getTimeOffset(outgoing) + block.getDuration(outgoing)).seconds,
            incomingStart = block.getTimeOffset(incoming).seconds,
        )
    }
}

internal fun Engine.hasRealTransition(outgoing: DesignBlock): Boolean {
    val transition = block.getTransition(outgoing)
    return block.isValid(transition)
}

internal fun Engine.transitionTrim(clip: DesignBlock): TransitionTrim {
    val siblings = block.getParent(clip)?.let(block::getChildren).orEmpty()
    val index = siblings.indexOf(clip)
    if (index < 0) return TransitionTrim()

    val lead = siblings.getOrNull(index - 1)
        ?.let { outgoing -> transitionOverlap(outgoing, clip) / 2 }
        ?: ZERO
    val tail = siblings.getOrNull(index + 1)
        ?.let { incoming -> transitionOverlap(clip, incoming) / 2 }
        ?: ZERO
    return TransitionTrim(lead = lead, tail = tail)
}

/** Maximum transition insets at either end, before the clip's own duration limits them. */
internal fun Engine.transitionTrimCaps(clip: DesignBlock): TransitionTrimCaps {
    val siblings = block.getParent(clip)?.let(block::getChildren).orEmpty()
    val index = siblings.indexOf(clip)
    if (index < 0) return TransitionTrimCaps()

    fun trimCap(
        outgoing: DesignBlock,
        incoming: DesignBlock,
        adjacent: DesignBlock,
    ): Duration {
        if (transitionOverlap(outgoing, incoming) == ZERO) return ZERO
        return minOf(
            block.getDuration(block.getTransition(outgoing)).seconds / 2,
            block.getDuration(adjacent).seconds / 4,
        )
    }

    val leadingCap = siblings.getOrNull(index - 1)
        ?.let { outgoing -> trimCap(outgoing, clip, outgoing) }
        ?: ZERO
    val trailingCap = siblings.getOrNull(index + 1)
        ?.let { incoming -> trimCap(clip, incoming, incoming) }
        ?: ZERO
    return TransitionTrimCaps(leadingCap, trailingCap)
}

internal data class TransitionTrimCaps(
    val lead: Duration = ZERO,
    val tail: Duration = ZERO,
) {
    private fun trim(rawDuration: Duration) = TransitionTrim(minOf(lead, rawDuration / 4), minOf(tail, rawDuration / 4))

    fun renderedDuration(rawDuration: Duration): Duration {
        val inset = trim(rawDuration)
        return rawDuration - inset.lead - inset.tail
    }

    /** Inverts the displayed width. Each edge either reaches its cap or hides a quarter of the raw duration. */
    fun timing(renderedDuration: Duration): TransitionTiming {
        val smallerCap = minOf(lead, tail)
        val largerCap = maxOf(lead, tail)
        val rawDuration = when {
            renderedDuration <= smallerCap * 2 -> renderedDuration * 2
            renderedDuration <= largerCap * 3 - smallerCap -> (renderedDuration + smallerCap) * 4 / 3
            else -> renderedDuration + smallerCap + largerCap
        }
        return TransitionTiming(rawDuration, trim(rawDuration))
    }
}

internal fun Engine.transitionOverlap(
    outgoing: DesignBlock,
    incoming: DesignBlock,
): Duration {
    val outgoingDuration = block.getDuration(outgoing).seconds
    val outgoingEnd = block.getTimeOffset(outgoing).seconds + outgoingDuration
    val incomingStart = block.getTimeOffset(incoming).seconds
    if (!clipsMeet(start = incomingStart, end = outgoingEnd)) {
        return ZERO
    }
    return transitionOverlapForDrop(outgoing, incoming)
}

/**
 * The saved overlap of the transition after [outgoing]. The engine ignores it next to a group clip, so a group cut
 * never overlaps.
 */
internal fun Engine.transitionOverlapApplies(
    outgoing: DesignBlock,
    incoming: DesignBlock,
): Boolean = block.getType(outgoing) != DesignBlockType.Group.key &&
    block.getType(incoming) != DesignBlockType.Group.key &&
    block.getBoolean(block.getTransition(outgoing), "transition/overlap")

/** A drop resolves adjacency from its proposed layout, before the clips' engine offsets have moved. */
internal fun Engine.transitionOverlapForDrop(
    outgoing: DesignBlock,
    incoming: DesignBlock,
): Duration {
    if (!block.supportsTransition(outgoing) ||
        !block.supportsTransition(incoming) ||
        !hasRealTransition(outgoing) ||
        !transitionOverlapApplies(outgoing, incoming)
    ) {
        return ZERO
    }
    val transition = block.getTransition(outgoing)
    val ratio = block.getFloat(transition, "transition/maxDurationRatio").toDouble()

    // A ratio up to half never meets the other transition of a clip.
    fun other(clip: DesignBlock?): Double = if (ratio > 0.5 && clip != null) requestedTransitionDuration(clip) else 0.0
    val siblings = block.getParent(outgoing)?.let(block::getChildren).orEmpty()
    val previous = siblings.getOrNull(siblings.indexOf(outgoing) - 1)
    return minOf(
        block.getDuration(transition),
        transitionDurationCap(block.getDuration(outgoing), ratio, other(previous)),
        transitionDurationCap(block.getDuration(incoming), ratio, other(incoming)),
    ).coerceAtLeast(0.0).seconds
}

/**
 * The longest part of a clip that one of its transitions may take, as the engine computes it: [ratio] of the clip,
 * and above half, never more than the clip leaves beside its other transition.
 */
internal fun transitionDurationCap(
    clipDuration: Double,
    ratio: Double,
    otherTransitionDuration: Double,
): Double {
    val clamped = ratio.coerceIn(0.0, 1.0)
    return minOf(clipDuration * clamped, maxOf(clipDuration * minOf(clamped, 0.5), clipDuration - otherTransitionDuration))
}

/** The requested duration of the transition that [clip] owns, or 0 without one. */
private fun Engine.requestedTransitionDuration(clip: DesignBlock): Double {
    if (!block.isValid(clip) || !block.supportsTransition(clip)) return 0.0
    val transition = block.getTransition(clip)
    if (!block.isValid(transition) || block.getType(transition) == "//ly.img.ubq/transition/none") return 0.0
    return block.getDuration(transition)
}

/** Maps each clip on [tracks] that has a transition to the clip that follows it on its track. */
internal fun Engine.transitionCuts(tracks: Iterable<DesignBlock>): Map<DesignBlock, DesignBlock?> = buildMap {
    tracks.forEach { track ->
        val children = block.getChildren(track)
        children.forEachIndexed { index, clip ->
            if (hasRealTransition(clip)) put(clip, children.getOrNull(index + 1))
        }
    }
}

/**
 * Waits for the next history update and tells whether one of [clips] has lost its transition by then. The engine
 * removes a transition whose clips no longer meet before it commits the undo step of an edit, so call this after the
 * edit, with the clips that had a transition before it.
 */
internal suspend fun Engine.awaitTransitionRemoved(clips: Collection<DesignBlock>): Boolean {
    if (clips.isEmpty()) return false
    editor.onHistoryUpdatedWithKind().firstOrNull { it == HistoryUpdate.UPDATED } ?: return false
    return clips.any { block.isValid(it) && !hasRealTransition(it) }
}

/**
 * The ends that a drag of the clip [clipId] draws at full length: the tail of the clip before it and the lead of the
 * clip after it, where it shares a transition with them. The drag can separate them.
 *
 * @param sortedClips The clips of the dragged clip's track, sorted by [Clip.timeOffset].
 * @return The released trim of each such clip by id, see [withReleasedTrim].
 */
internal fun releaseTransitionTrim(
    sortedClips: List<Clip>,
    clipId: DesignBlock,
): Map<DesignBlock, TransitionTrim> {
    val index = sortedClips.indexOfFirst { it.id == clipId }
    val clip = sortedClips.getOrNull(index) ?: return emptyMap()
    return buildMap {
        val previous = sortedClips.getOrNull(index - 1)
        if (previous != null && clip.transitionTrimLead > ZERO && previous.transitionTrimTail > ZERO) {
            put(previous.id, TransitionTrim(tail = previous.transitionTrimTail))
        }
        val next = sortedClips.getOrNull(index + 1)
        if (next != null && clip.transitionTrimTail > ZERO && next.transitionTrimLead > ZERO) {
            put(next.id, TransitionTrim(lead = next.transitionTrimLead))
        }
    }
}

/**
 * The clip with its [released] trim drawn at full length. A drop can remove the transition before the drag preview
 * clears, so the clip releases no more than the trim it has now.
 */
internal fun Clip.withReleasedTrim(released: TransitionTrim): Clip {
    val lead = minOf(released.lead, transitionTrimLead)
    val tail = minOf(released.tail, transitionTrimTail)
    return copy(
        timeOffset = timeOffset - lead,
        duration = duration + lead + tail,
        transitionTrimLead = transitionTrimLead - lead,
        transitionTrimTail = transitionTrimTail - tail,
    )
}

/**
 * A clip of the target track of a drop. [timeOffset] and [duration] are the raw engine timing before the drop.
 * [drawnStart] and [drawnEnd] are where the drag draws the clip at the drop.
 */
internal data class DropClip(
    val id: DesignBlock,
    val timeOffset: Duration,
    val duration: Duration,
    val drawnStart: Duration,
    val drawnEnd: Duration,
)

/**
 * Converts the drawn layout of a drop to raw engine offsets. [clips] are the clips of the target track in track order.
 * A clip in [movedClips] starts where it is drawn, and the drag draws [draggedClip] at its full length. A clip that
 * meets the clip before it in the drawing, where one of the two moved, joins that clip, overlapped by their
 * transition. [draggedClip] joins a next clip that did not move the same way, so a drop against either partner keeps
 * the pair as it was. Any other clip keeps its raw offset. Then each clip moves right until it overlaps its
 * predecessor by no more than their transition, because a removed transition gives the outgoing clip back the tail
 * that the timeline trimmed.
 *
 * @param movedClips The dragged clip and the clips that the drop cascade moved.
 * @return The raw offsets that differ from the current ones.
 */
internal fun computeDropOffsets(
    clips: List<DropClip>,
    draggedClip: DesignBlock,
    movedClips: Set<DesignBlock>,
    transitionOverlap: (outgoing: DesignBlock, incoming: DesignBlock) -> Duration,
): Map<DesignBlock, Duration> {
    val offsets = mutableMapOf<DesignBlock, Duration>()
    var previous: DropClip? = null
    var previousEnd = ZERO
    var previousMoved = false
    for ((index, clip) in clips.withIndex()) {
        val overlap = previous?.let { transitionOverlap(it.id, clip.id) } ?: ZERO
        val joinedStart = previousEnd - overlap
        val isMoved = clip.id in movedClips
        val next = clips.getOrNull(index + 1)
        var start = if (isMoved) clip.drawnStart else clip.timeOffset
        if (previous != null && (isMoved || previousMoved) && clipsMeet(start = clip.drawnStart, end = previous.drawnEnd)) {
            start = joinedStart
        } else if (clip.id == draggedClip &&
            next != null &&
            next.id !in movedClips &&
            clipsMeet(start = next.drawnStart, end = clip.drawnEnd)
        ) {
            start = next.timeOffset + transitionOverlap(clip.id, next.id) - clip.duration
        }
        if (previous != null) {
            start = maxOf(start, joinedStart)
        }
        if (start != clip.timeOffset) offsets[clip.id] = start
        previous = clip
        previousEnd = start + clip.duration
        previousMoved = isMoved || start != clip.timeOffset
    }
    return offsets
}

internal data class TransitionTrim(
    val lead: Duration = ZERO,
    val tail: Duration = ZERO,
)

internal data class TransitionTiming(
    val rawDuration: Duration,
    val trim: TransitionTrim = TransitionTrim(),
)
