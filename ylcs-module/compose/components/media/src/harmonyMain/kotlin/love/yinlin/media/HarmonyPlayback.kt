@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.media

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import love.yinlin.extension.catchingError
import platform.harmony.media.*
import kotlin.time.Duration.Companion.milliseconds

internal data class HarmonyPlaybackState(
    val playing: Boolean = false,
    val position: Long = 0L,
    val duration: Long = 0L,
    val error: Throwable? = null,
)

/** Serializes controls and publication of player state on the main dispatcher. */
internal class HarmonyPlayback(
    private val scope: CoroutineScope,
    private val usage: OH_AudioStream_Usage,
    private val mixWithOtherAudio: Boolean = true,
    private val onChanged: (HarmonyPlaybackState) -> Unit,
    private val onEnded: suspend () -> Unit = {},
) : AutoCloseable {
    var source: HarmonyAVPlayer? = null
        private set

    private var watcher: Job? = null
    private var closed = false
    private var ready = false
    private var wantsPlay = false
    private var pendingSeek: Long? = null
    private var observedState: AVPlayerState = AV_IDLE
    private var lastControl: Pair<AVPlayerState, Boolean>? = null
    private var snapshot = HarmonyPlaybackState()

    suspend fun load(path: String, playing: Boolean, video: Boolean = false, loop: Boolean = false, localFile: Boolean = false) {
        check(!closed)
        stop()
        val current = HarmonyAVPlayer(usage, mixWithOtherAudio)
        source = current
        wantsPlay = playing

        try {
            current.prepare(path, video, loop, localFile)
            check(source === current)
            ready = true
            observedState = current.state()
            applyControls(current, observedState)
            publish(HarmonyPlaybackState(duration = current.duration()))
            watcher = scope.launch { observe(current) }
        }
        catch (failure: Throwable) {
            if (source === current) {
                stop()
                if (failure !is CancellationException) publish(HarmonyPlaybackState(error = failure))
            }
            throw failure
        }
    }

    fun play() {
        wantsPlay = true
        command()
    }

    fun pause() {
        wantsPlay = false
        command()
    }

    fun seek(position: Long) {
        if (source != null) {
            pendingSeek = position
            command()
        }
    }

    fun stop() {
        watcher?.cancel()
        watcher = null
        val previous = source
        source = null
        ready = false
        wantsPlay = false
        pendingSeek = null
        observedState = AV_IDLE
        lastControl = null
        previous?.close()
        publish(HarmonyPlaybackState())
    }

    override fun close() {
        if (closed) return
        closed = true
        stop()
    }

    private fun command() {
        val current = source ?: return
        if (!ready) return
        val failure = catchingError { applyControls(current, current.state()) }
        if (failure != null) fail(failure)
    }

    private suspend fun observe(current: HarmonyAVPlayer) {
        while (scope.isActive && source === current && ready) {
            val failure = catchingError {
                val state = current.state()
                val ended = state == AV_COMPLETED && observedState != AV_COMPLETED
                val interrupted = state == AV_PAUSED && observedState == AV_PLAYING && lastControl != (AV_PLAYING to false)
                if (state != observedState) lastControl = null
                observedState = state

                if (ended || interrupted) wantsPlay = false
                else applyControls(current, state)

                val duration = current.duration().takeIf { it > 0L } ?: snapshot.duration
                val position = if (state == AV_COMPLETED && duration > 0L) duration else current.position()
                publish(HarmonyPlaybackState(state == AV_PLAYING, position, duration))
                if (ended) scope.launch { if (source === current) onEnded() }
            }
            if (failure != null) {
                fail(failure)
                return
            }
            delay(50.milliseconds)
        }
    }

    private fun applyControls(current: HarmonyAVPlayer, state: AVPlayerState) {
        if (state == AV_PLAYING || state == AV_PAUSED) {
            pendingSeek?.let {
                current.seek(it)
                pendingSeek = null
            }
        }

        val requested = state to wantsPlay
        if (lastControl == requested) return
        if (wantsPlay && (state == AV_PREPARED || state == AV_PAUSED || state == AV_COMPLETED)) current.play()
        else if (!wantsPlay && state == AV_PLAYING) current.pause()
        else return
        lastControl = requested
    }

    private fun fail(error: Throwable) {
        val failed = snapshot.copy(playing = false, error = error)
        stop()
        publish(failed)
    }

    private fun publish(state: HarmonyPlaybackState) {
        if (snapshot != state) {
            snapshot = state
            onChanged(state)
        }
    }
}
