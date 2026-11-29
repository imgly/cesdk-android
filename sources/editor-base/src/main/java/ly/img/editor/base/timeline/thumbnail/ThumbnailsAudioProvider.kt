package ly.img.editor.base.timeline.thumbnail
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ly.img.editor.base.timeline.clip.Clip
import ly.img.editor.base.timeline.state.TimelineConfiguration
import ly.img.engine.Engine
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/**
 * Provider for audio clip waveform data.
 * Fetches real audio samples from the engine to render actual waveform visualization.
 *
 * The provider fetches audio samples from the engine via generateAudioThumbnailSequence
 * and the view renders the samples as vertical bars representing audio amplitude.
 */
class ThumbnailsAudioProvider(
    private val engine: Engine,
    private val scope: CoroutineScope,
) : ThumbnailsProvider {
    private var _samples = mutableStateOf(emptyList<Float>())

    /**
     * The audio waveform samples. Each value represents the amplitude (0.0 to 1.0)
     * at that point in time. Used to render waveform bars.
     */
    val samples: List<Float>
        get() = _samples.value

    private var _loadedTrimOffset = mutableStateOf(0.seconds)

    /**
     * The trim offset at which the current waveform samples were generated.
     * Used to compute a visual offset during trim gestures so the waveform
     * stays in place until the gesture ends and new samples are fetched.
     */
    val loadedTrimOffset: Duration
        get() = _loadedTrimOffset.value

    private var _loadedDuration = mutableStateOf(0.seconds)

    /** The clip duration at which the current waveform samples were generated. */
    val loadedDuration: Duration
        get() = _loadedDuration.value

    /**
     * Loading state is true when samples haven't been fetched yet.
     */
    override val isLoading: Boolean
        get() = _samples.value.isEmpty()

    private var job: Job? = null
    private var requestedTrimOffset: Duration = 0.seconds
    private var requestedDuration: Duration = 0.seconds
    private var requestedNumberOfSamples: Int = 0
    private var requestedHasAudioResource: Boolean = false
    private var requestedAudioUri: String = ""
    private var requestedLoopPassSeconds: Double? = null
    private var lastLiveBufferRefreshRealtimeMs: Long = 0L

    override fun loadContent(
        clip: Clip,
        width: Dp,
    ) {
        val barStride = TimelineConfiguration.audioWaveformBarWidth + TimelineConfiguration.audioWaveformBarGap
        val numberOfSamples = (width / barStride).toInt().coerceAtLeast(1)
        val audioUri = if (clip.hasAudioResource) {
            runCatching { engine.block.getString(clip.id, "audio/fileURI") }.getOrDefault("")
        } else {
            ""
        }
        val isLiveBufferResource = clip.isLiveBufferRecording
        val now = SystemClock.elapsedRealtime()

        // The pass of a looping clip needs its loaded media, so a load or a new trim length changes the request.
        val loopPassSeconds = loopPassSeconds(clip)
        val sameRequest = clip.trimOffset == requestedTrimOffset &&
            loopPassSeconds == requestedLoopPassSeconds &&
            clip.duration == requestedDuration &&
            numberOfSamples == requestedNumberOfSamples &&
            clip.hasAudioResource == requestedHasAudioResource &&
            audioUri == requestedAudioUri

        if (sameRequest) {
            if (job?.isActive == true) return
            if (_loadedTrimOffset.value == clip.trimOffset && _loadedDuration.value == clip.duration) return
        }

        if (
            isLiveBufferResource &&
            _samples.value.isNotEmpty() &&
            now - lastLiveBufferRefreshRealtimeMs < LIVE_BUFFER_THUMBNAIL_REFRESH_INTERVAL_MS
        ) {
            return
        }

        job?.cancel()
        requestedTrimOffset = clip.trimOffset
        requestedDuration = clip.duration
        requestedNumberOfSamples = numberOfSamples
        requestedHasAudioResource = clip.hasAudioResource
        requestedAudioUri = audioUri
        requestedLoopPassSeconds = loopPassSeconds

        // Draft voiceover clips do not have an audio resource yet.
        // Avoid hammering engine thumbnail generation with failing requests.
        if (!clip.hasAudioResource) {
            _samples.value = listOf(0f)
            _loadedTrimOffset.value = clip.trimOffset
            _loadedDuration.value = clip.duration
            return
        }

        val trimOffset = clip.trimOffset
        val duration = clip.duration
        val trimOffsetSeconds = trimOffset.toDouble(DurationUnit.SECONDS)
        val durationSeconds = duration.toDouble(DurationUnit.SECONDS)

        suspend fun loadWaveformSamples(): Boolean {
            // A retry runs after the media loads, so it reads the pass again.
            val passSeconds = loopPassSeconds(clip)
            val passSamples = passSeconds?.let { (numberOfSamples * it / durationSeconds).roundToInt().coerceAtLeast(1) }
                ?: numberOfSamples
            val timeEnd = trimOffsetSeconds + (passSeconds ?: durationSeconds)
            val samples = buildList<Float> {
                engine.block.generateAudioThumbnailSequence(
                    block = clip.trimmableId,
                    samplesPerChunk = passSamples,
                    timeBegin = trimOffsetSeconds,
                    timeEnd = timeEnd,
                    numberOfSamples = passSamples,
                    numberOfChannels = 1,
                ).collect { result ->
                    addAll(result.samples)
                }
            }
            if (samples.isEmpty()) return false
            _samples.value = if (passSeconds != null) {
                // Bar i shows the sample of the pass that plays at i / numberOfSamples of the clip. The small epsilon
                // keeps a bar that falls on a sample boundary from rounding down to the sample before it.
                val samplesPerBar = samples.size * durationSeconds / (numberOfSamples * passSeconds)
                List(numberOfSamples) { i -> samples[floor(i * samplesPerBar + 1e-6).toInt() % samples.size] }
            } else if (samples.size <= numberOfSamples) {
                samples
            } else {
                samples.subList(0, numberOfSamples)
            }
            _loadedTrimOffset.value = trimOffset
            _loadedDuration.value = duration
            return true
        }

        suspend fun tryLoadWaveformSamples(): Boolean = runCatching {
            loadWaveformSamples()
        }.getOrElse { throwable ->
            if (throwable is CancellationException) throw throwable
            false
        }

        job = scope.launch {
            if (isLiveBufferResource) {
                if (tryLoadWaveformSamples()) {
                    lastLiveBufferRefreshRealtimeMs = SystemClock.elapsedRealtime()
                }
                return@launch
            }

            if (tryLoadWaveformSamples()) return@launch

            runCatching { engine.block.forceLoadAVResource(clip.trimmableId) }

            repeat(20) { attempt ->
                if (attempt > 0) {
                    delay(100)
                }
                val isResourceLoaded = runCatching {
                    engine.block.isAVResourceLoaded(clip.trimmableId)
                }.getOrDefault(false)
                if (!isResourceLoaded) {
                    return@repeat
                }
                if (tryLoadWaveformSamples()) return@launch
            }

            _samples.value = emptyList()
        }
    }

    override fun cancel() {
        job?.cancel()
    }

    /**
     * The length in seconds of one pass of a looping clip that repeats it, or `null` when the clip plays its media once.
     * A pass is the trim length, up to the media end after the trim offset.
     */
    private fun loopPassSeconds(clip: Clip): Double? {
        if (!clip.isLooping) return null
        // The engine reads the trim length and the footage only from loaded media, unlike the clip's fallback values.
        val trimLength = runCatching { engine.block.getTrimLength(clip.trimmableId) }.getOrNull() ?: return null
        val footage = runCatching { engine.block.getAVResourceTotalDuration(clip.trimmableId) }.getOrNull() ?: return null
        val speed = clip.playbackSpeed.takeIf { it > 0f } ?: 1f
        val pass = minOf(trimLength, footage / speed - clip.trimOffset.toDouble(DurationUnit.SECONDS))
        return pass.takeIf { it > 0.0 && it < clip.duration.toDouble(DurationUnit.SECONDS) }
    }
}

private const val LIVE_BUFFER_THUMBNAIL_REFRESH_INTERVAL_MS = 400L
