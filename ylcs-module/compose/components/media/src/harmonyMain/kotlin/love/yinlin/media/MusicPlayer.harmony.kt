package love.yinlin.media

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import love.yinlin.compose.data.media.MediaPlayMode
import love.yinlin.concurrent.atomic
import love.yinlin.coroutines.Coroutines
import love.yinlin.coroutines.mainImmediateContext
import love.yinlin.extension.catchingError
import love.yinlin.extension.enumNext
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.PlatformContextProvider
import love.yinlin.platform.harmony.core.HarmonyAVPlayer.AudioUsage
import kotlin.time.TimeSource
import kotlin.time.Duration.Companion.milliseconds

internal class HarmonyMusicPlayer(fetcher: MediaMetadataFetcher) : CommonMusicPlayer(fetcher) {
    private val scope = CoroutineScope(SupervisorJob() + mainImmediateContext)
    private val released = atomic(false)
    private var lastNotification = TimeSource.Monotonic.markNow()
    private var notifiedPosition = -1L
    private var transitioning = false

    private var avSession: HarmonyAVSession? = null

    private val playback = HarmonyPlayback(
        scope = scope,
        usage = AudioUsage.Music,
        mixWithOtherAudio = !fetcher.audioFocus,
        onChanged = ::synchronize,
        onEnded = ::onTrackEnded
    )

    override suspend fun init(context: PlatformContext) = Coroutines.mainImmediate {
        if (!released.value) {
            isInit = true
            error = null
        }
    }

    override suspend fun bind(context: PlatformContextProvider) = Coroutines.mainImmediate {
        if (released.value) return@mainImmediate
        val previous = avSession
        avSession = null
        previous?.release()

        val session = HarmonyAVSession.create(
            scope = scope,
            context = context,
            onPlay = ::play,
            onPause = ::pause,
            onStop = ::stop,
            onNext = ::gotoNext,
            onPrevious = ::gotoPrevious,
            onSeek = ::seekTo,
            onLoopMode = ::switchLoopMode,
        ) ?: return@mainImmediate
        avSession = session
        syncSession(isPlaying)
    }

    override suspend fun play() = Coroutines.mainImmediate {
        if (!released.value && isInit && isReady) playback.play()
    }

    override suspend fun pause() = Coroutines.mainImmediate {
        if (!released.value && isInit) playback.pause()
    }

    override suspend fun seekTo(position: Long) = Coroutines.mainImmediate {
        if (!released.value && isInit && isReady) playback.seek(position)
    }

    override suspend fun innerStop() = Coroutines.mainImmediate {
        if (!released.value) {
            transitioning = false
            playback.stop()
            currentId = null
            avSession?.onStopped()
        }
    }

    override suspend fun innerGotoIndex(path: String, playing: Boolean): Boolean = Coroutines.mainImmediate {
        if (!isInit || released.value) return@mainImmediate false
        val id = musicList.getOrNull(currentIndex) ?: return@mainImmediate false
        notifiedPosition = -1L
        error = null
        transitioning = playing

        val failure = catchingError { playback.load(path, playing) }
        transitioning = false
        if (failure != null) {
            error = failure
            return@mainImmediate false
        }

        currentId = id
        syncSession(playing)
        listener?.onMusicChanged(id)
        true
    }

    private fun syncSession(
        playing: Boolean = isPlaying,
        withTrack: Boolean = true,
        transitioning: Boolean = false,
    ) {
        val session = avSession ?: return
        if (withTrack) {
            val id = currentId ?: return
            session.onTrackChanged(
                id = id,
                metadata = fetcher.extractMetadata(id),
                coverUri = fetcher.extractCoverUri(id),
                lyricUri = fetcher.extractLyricUri(id),
                duration = duration,
            )
        }
        session.onPlaybackChanged(
            isPlaying = playing,
            position = position,
            duration = duration,
            playMode = playMode,
            transitioning = transitioning,
        )
    }

    private suspend fun switchLoopMode() {
        updatePlayMode(enumNext(playMode))
        syncSession(withTrack = false)
    }

    private fun synchronize(state: HarmonyPlaybackState) {
        if (released.value) return
        val playbackChanged = isPlaying != state.playing
        isPlaying = state.playing
        position = state.position
        duration = state.duration

        if (state.error != null) error = state.error

        syncSession(withTrack = false, transitioning = transitioning)

        if (position != notifiedPosition &&
            (playbackChanged || position == duration || lastNotification.elapsedNow() >= fetcher.interval.coerceAtLeast(1L).milliseconds)) {
            notifiedPosition = position
            lastNotification = TimeSource.Monotonic.markNow()
            listener?.onPositionChanged(position)
        }
    }

    private suspend fun onTrackEnded() {
        if (released.value || !isInit || !isReady) return

        internalGotoIndex(when (playMode) {
            MediaPlayMode.Order -> loopNextIndex
            MediaPlayMode.Loop -> currentIndex
            MediaPlayMode.Random -> randomNextIndex ?: reshuffled()
        })
    }

    override fun release() {
        if (!released.compareAndSet(expect = false, update = true)) return

        Coroutines.dispatchUI {
            avSession?.release()
            avSession = null
            playback.close()
            scope.cancel()
            musicList.clear()
            currentIndex = -1
            resetShuffled()
            currentId = null
            isInit = false
            isPlaying = false
            position = 0L
            duration = 0L
            error = null
            listener = null
        }
    }
}

actual fun buildMusicPlayer(fetcher: MediaMetadataFetcher): MusicPlayer = HarmonyMusicPlayer(fetcher)
