package com.mennoxos.stash.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Scene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val position: Long = 0,
    val duration: Long = 0,
    val bufferedPosition: Long = 0,
    val streamLabel: String = "",
    val error: String? = null,
    val ended: Boolean = false,
    val speed: Float = 1f,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
)

/**
 * ExoPlayer set up for Stash:
 *  - every request goes through the app's OkHttp client (ApiKey header, shared connection pool),
 *  - decoder fallback on, generous buffers for home-server Wi-Fi,
 *  - when a stream fails (unsupported codec, broken file, transcoder hiccup) it moves to the next
 *    stream from [StreamPicker] at the same position, and retries a network error once before that,
 *  - reports play time to [PlaybackReporter] once a second.
 */
@OptIn(UnstableApi::class)
class StashPlayer(context: Context, private val source: String = "player") {

    val exo: ExoPlayer
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null
    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state

    var scene: Scene? = null
        private set
    private var choices: List<StreamChoice> = emptyList()
    private var choiceIndex = 0
    private var networkRetries = 0
    var reportPlayback = true

    /** For plain clips (not Stash scenes): known length, and a way to get fresh links once they expire. */
    private var clipDurationSec = 0.0
    private var refresher: (suspend () -> List<StreamChoice>)? = null
    private var refreshed = false

    /** Free-form label owners use to know what is loaded (the shorts feed stores its item key). */
    var tag: String? = null

    init {
        val container = StashApp.container
        val dataSource = OkHttpDataSource.Factory(container.client.http)
            .setUserAgent("StashMobile/0.1 (Android)")
        val renderers = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 1_500, 3_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        exo = ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setLoadControl(loadControl)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        exo.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = publish()

            override fun onPlayerError(error: PlaybackException) {
                Log.w(TAG, "playback error on ${choices.getOrNull(choiceIndex)?.label}: ${error.errorCodeName}", error)
                handleError(error)
            }
        })
    }

    /** Loads [scene] at [startSec]; picks the best stream and starts playing if [play]. */
    fun load(scene: Scene, startSec: Double = 0.0, play: Boolean = true, preferDirect: Boolean = true) {
        if (reportPlayback) StashApp.container.reporter.stop()
        this.scene = scene
        clipId = null
        clipDurationSec = 0.0
        refresher = null
        val client = StashApp.container.client
        choices = StreamPicker.choices(scene, preferDirect) { client.resolve(it) }
        choiceIndex = 0
        networkRetries = 0
        _state.value = PlayerUiState()
        if (choices.isEmpty()) {
            _state.value = PlayerUiState(error = "This scene has no stream")
            return
        }
        prepareCurrent((startSec * 1000).toLong(), play)
        if (reportPlayback) StashApp.container.reporter.start(scene, startSec, source)
        startTicker()
    }

    /**
     * Loads a plain clip that isn't a Stash scene (e.g. RedGifs): [streams] in order of preference.
     * When every stream fails (links expired, or the phone changed network), [refresh] is asked once
     * for new links and playback resumes where it stopped. Never reported to Stash.
     */
    fun loadClip(id: String, streams: List<StreamChoice>, durationSec: Double = 0.0, play: Boolean = true, refresh: (suspend () -> List<StreamChoice>)? = null) {
        if (reportPlayback && scene != null) StashApp.container.reporter.stop()
        scene = null
        clipId = id
        clipDurationSec = durationSec
        refresher = refresh
        refreshed = false
        choices = streams
        choiceIndex = 0
        networkRetries = 0
        _state.value = PlayerUiState()
        if (choices.isEmpty()) {
            _state.value = PlayerUiState(error = "This clip has no video")
            return
        }
        prepareCurrent(0, play)
        startTicker()
    }

    /** Id of the clip loaded with [loadClip], or null for a Stash scene. */
    var clipId: String? = null
        private set

    private fun prepareCurrent(positionMs: Long, play: Boolean) {
        val c = choices[choiceIndex]
        val item = MediaItem.Builder().setUri(c.url).setMediaId(scene?.id ?: clipId ?: "").apply { c.mime?.let { setMimeType(it) } }.build()
        exo.setMediaItem(item, positionMs.coerceAtLeast(0))
        exo.prepare()
        exo.playWhenReady = play
        _state.value = _state.value.copy(streamLabel = c.label, error = null)
    }

    private fun handleError(error: PlaybackException) {
        val pos = exo.currentPosition.takeIf { it > 0 } ?: 0
        val network = error.errorCode in PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED..PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW
        if (network && networkRetries < 2) {
            networkRetries++
            scope.launch {
                delay(1500L * networkRetries)
                prepareCurrent(pos, true)
            }
            return
        }
        if (choiceIndex + 1 < choices.size) {
            choiceIndex++
            networkRetries = 0
            Log.i(TAG, "falling back to ${choices[choiceIndex].label}")
            prepareCurrent(pos, true)
        } else if (refresher != null && !refreshed) {
            refreshed = true
            val refresh = refresher!!
            Log.i(TAG, "all links failed, asking for fresh ones")
            scope.launch {
                val fresh = runCatching { refresh() }.getOrNull().orEmpty()
                if (fresh.isEmpty()) {
                    _state.value = _state.value.copy(error = friendly(error))
                } else {
                    choices = fresh
                    choiceIndex = 0
                    networkRetries = 0
                    prepareCurrent(pos, true)
                }
            }
        } else {
            _state.value = _state.value.copy(error = friendly(error))
        }
    }

    private fun friendly(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            if (clipId != null) "The clip's link stopped working. Tap to retry" else "The server refused the stream (check the API key)"
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Can't reach the server"
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "This device can't decode the video, and no transcode worked"
        else -> "Playback failed: ${e.errorCodeName}"
    }

    /** Try again from the first stream (after an error). */
    fun retry() {
        if (choices.isEmpty()) return
        val pos = exo.currentPosition
        refreshed = false
        choiceIndex = 0
        networkRetries = 0
        prepareCurrent(pos, true)
    }

    /** Switch to a specific stream from the quality menu. */
    fun selectStream(index: Int) {
        if (index !in choices.indices) return
        val pos = exo.currentPosition
        choiceIndex = index
        prepareCurrent(pos, exo.playWhenReady)
    }

    fun streams(): List<StreamChoice> = choices
    fun currentStreamIndex() = choiceIndex

    fun seekBy(ms: Long) {
        val d = exo.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        exo.seekTo((exo.currentPosition + ms).coerceIn(0, d))
        publish()
    }

    fun seekTo(ms: Long) {
        exo.seekTo(ms.coerceAtLeast(0))
        publish()
    }

    fun togglePlay() {
        if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0)
        exo.playWhenReady = !exo.playWhenReady
        publish()
    }

    fun setSpeed(speed: Float) {
        exo.playbackParameters = PlaybackParameters(speed)
        publish()
    }

    fun setLooping(loop: Boolean) {
        exo.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun setMuted(muted: Boolean) {
        exo.volume = if (muted) 0f else 1f
    }

    private fun publish() {
        val d = exo.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: (((scene?.duration ?: clipDurationSec)) * 1000).toLong()
        val vs = exo.videoSize
        _state.value = _state.value.copy(
            isPlaying = exo.isPlaying,
            buffering = exo.playbackState == Player.STATE_BUFFERING,
            position = exo.currentPosition,
            duration = d,
            bufferedPosition = exo.bufferedPosition,
            ended = exo.playbackState == Player.STATE_ENDED,
            speed = exo.playbackParameters.speed,
            videoWidth = vs.width,
            videoHeight = vs.height,
        )
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                publish()
                val s = scene
                if (s != null && reportPlayback) {
                    StashApp.container.reporter.tick(s.id, exo.currentPosition / 1000.0, exo.isPlaying, exo.playbackParameters.speed)
                }
                delay(if (exo.isPlaying) 500 else 1000)
            }
        }
    }

    fun pause() {
        exo.playWhenReady = false
        publish()
    }

    fun release() {
        if (reportPlayback && scene != null) StashApp.container.reporter.stop()
        ticker?.cancel()
        scope.cancel()
        exo.release()
    }

    companion object { private const val TAG = "StashPlayer" }
}
