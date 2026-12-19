@file:OptIn(ExperimentalCoroutinesApi::class)
package love.yinlin.media

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import love.yinlin.compose.data.media.MediaInfo
import love.yinlin.compose.data.media.MediaPlayMode
import love.yinlin.coroutines.Coroutines
import love.yinlin.extension.DateEx
import love.yinlin.extension.catchingError
import love.yinlin.extension.catchingNull
import love.yinlin.foundation.PlatformContextProvider
import love.yinlin.foundation.parser.lrc.Lrc
import love.yinlin.fs.File
import love.yinlin.platform.harmony.arkts.ArkModuleSource
import love.yinlin.platform.harmony.arkts.loadArkExports
import love.yinlin.platform.harmony.core.HarmonyLog
import love.yinlin.platform.harmony.napi.ArkReference
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi
import love.yinlin.platform.harmony.napi.promise
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

internal class HarmonyAVSession private constructor(
    private val scope: CoroutineScope,
    private val context: PlatformContextProvider,
    private val session: ArkReference,
    private val wantAgent: ArkReference,
    private val onPlay: suspend () -> Unit,
    private val onPause: suspend () -> Unit,
    private val onStop: suspend () -> Unit,
    private val onNext: suspend () -> Unit,
    private val onPrevious: suspend () -> Unit,
    private val onSeek: suspend (Long) -> Unit,
    private val onLoopMode: suspend () -> Unit,
) {
    private data class Track(
        val id: String,
        val info: MediaInfo?,
        val coverUri: String?,
        val lyricUri: String?,
    )

    private data class PlaybackStateRequest(
        val stateCode: Int,
        val position: Long,
        val duration: Long,
        val playMode: MediaPlayMode,
        val deactivateAfter: Boolean = false,
    )

    private enum class BackgroundTarget { Running, Paused, Stopped }

    private val track = MutableStateFlow<Track?>(null)
    private val playbackState = MutableStateFlow<PlaybackStateRequest?>(null)
    private val backgroundTarget = MutableStateFlow(BackgroundTarget.Stopped)

    private val sessionLock = Mutex()
    private val backgroundLock = Mutex()
    private val jobs: MutableList<Job> = []

    private var currentDuration = 0L
    private var sessionActive = false
    private var backgroundRunning = false
    private var released = false

    private var lastReportedPlaying: Boolean? = null
    private var lastReportedMode: MediaPlayMode? = null
    private var lastReportedPosition = -1L
    private var lastReportedDuration = -1L
    private var lastReportedAt = TimeSource.Monotonic.markNow()

    fun onTrackChanged(id: String?, metadata: MediaInfo?, coverUri: String?, lyricUri: String?, duration: Long) {
        if (released) return
        if (id == null) {
            track.value = null
            currentDuration = 0L
            return
        }
        currentDuration = duration.coerceAtLeast(0L)
        lastReportedPlaying = null
        lastReportedPosition = -1L
        lastReportedDuration = -1L
        track.value = Track(id, metadata, coverUri, lyricUri)
    }

    fun onPlaybackChanged(
        isPlaying: Boolean,
        position: Long,
        duration: Long,
        playMode: MediaPlayMode,
        transitioning: Boolean = false,
    ) {
        if (released) return
        val normalizedDuration = duration.coerceAtLeast(0L)
        if (normalizedDuration > 0L && normalizedDuration != currentDuration) currentDuration = normalizedDuration
        if (transitioning) return

        if (isPlaying) backgroundTarget.value = BackgroundTarget.Running
        else if (backgroundTarget.value == BackgroundTarget.Running) backgroundTarget.value = BackgroundTarget.Paused

        val now = TimeSource.Monotonic.markNow()
        val elapsedMs = lastReportedAt.elapsedNow().inWholeMilliseconds
        val expectedPosition = if (lastReportedPlaying == true && lastReportedPosition >= 0L) lastReportedPosition + elapsedMs else lastReportedPosition
        val jumped = lastReportedPosition < 0L || abs(position - expectedPosition) > 1500L
        val shouldSyncState = lastReportedPlaying != isPlaying || lastReportedMode != playMode || jumped || lastReportedDuration != currentDuration

        if (shouldSyncState && (isPlaying || track.value != null)) {
            lastReportedPlaying = isPlaying
            lastReportedMode = playMode
            lastReportedPosition = position
            lastReportedDuration = currentDuration
            lastReportedAt = now
            playbackState.value = PlaybackStateRequest(
                stateCode = if (isPlaying) PlaybackStatePlay else PlaybackStatePause,
                position = position,
                duration = currentDuration,
                playMode = playMode,
            )
        }
    }

    fun onStopped() {
        if (released) return
        track.value = null
        currentDuration = 0L
        lastReportedPlaying = null
        lastReportedPosition = -1L
        lastReportedDuration = -1L
        backgroundTarget.value = BackgroundTarget.Stopped
        playbackState.value = PlaybackStateRequest(
            stateCode = PlaybackStateStop,
            position = 0L,
            duration = 0L,
            playMode = lastReportedMode ?: MediaPlayMode.Order,
            deactivateAfter = true,
        )
    }

    fun release() {
        if (released) return
        released = true
        jobs.forEach { it.cancel() }
        jobs.clear()
        playbackState.value = null
        sessionActive = false

        if (backgroundRunning) {
            backgroundRunning = false
            catchingError {
                withAbilityContext(context) { abilityContext ->
                    val bgModule = loadArkExports(BackgroundTaskModule)
                    call(bgModule, "stopBackgroundRunning", abilityContext)
                }
            }
        }

        catchingError {
            session.withValue { target ->
                call(target, "destroy")
            }
        }
        session.close()
        wantAgent.close()
    }

    private fun start() {
        jobs += scope.launch {
            track.collectLatest { current ->
                if (current != null) {
                    activateSession()
                    syncMetadata(current)
                }
            }
        }
        jobs += scope.launch {
            playbackState.filterNotNull().collect { request ->
                if (!request.deactivateAfter) activateSession()
                updatePlaybackState(request.stateCode, request.position, request.duration, request.playMode)
                if (request.deactivateAfter && playbackState.value == request) deactivateSession()
            }
        }
        jobs += scope.launch {
            backgroundTarget
                .transformLatest { target ->
                    if (target == BackgroundTarget.Paused) delay(5.seconds)
                    emit(target == BackgroundTarget.Running)
                }
                .distinctUntilChanged()
                .collect { running ->
                    if (running) startBackgroundRunning() else stopBackgroundRunning()
                }
        }
    }

    private suspend fun syncMetadata(item: Track) {
        var pixelMapRef: ArkReference? = null
        try {
            if (!item.coverUri.isNullOrBlank()) pixelMapRef = loadCoverPixelMap(item.coverUri)
            val lyric = loadFormattedLyric(item.lyricUri)
            val title = item.info?.name ?: item.id
            val artist = item.info?.singer.orEmpty()
            val album = item.info?.album.orEmpty()
            val duration = currentDuration

            val failure = catchingError {
                session.withValue { target ->
                    val metadata = objectValue()
                    put(metadata, "assetId", string(item.id))
                    put(metadata, "title", string(title))
                    if (artist.isNotEmpty()) put(metadata, "artist", string(artist))
                    if (album.isNotEmpty()) put(metadata, "album", string(album))
                    if (duration > 0L) put(metadata, "duration", number(duration.toDouble()))
                    if (!lyric.isNullOrEmpty()) put(metadata, "lyric", string(lyric))
                    pixelMapRef?.let { ref -> put(metadata, "mediaImage", resolve(ref)) }
                    promise(call(target, "setAVMetadata", metadata)) {}
                }.await()
            }
            if (failure != null) HarmonyLog.warn(Tag, "Failed to update AVMetadata: ${failure.message}")
        }
        finally {
            pixelMapRef?.let { ref ->
                catchingError { ref.withValue { map -> call(map, "release") } }
                ref.close()
            }
        }
    }

    private suspend fun activateSession(): Boolean = sessionLock.withLock {
        if (released) return@withLock false
        if (sessionActive) return@withLock true
        val failure = catchingError {
            session.withValue { target -> promise(call(target, "activate")) {} }.await()
        }
        if (failure != null) {
            HarmonyLog.warn(Tag, "Failed to activate AVSession: ${failure.message}")
            false
        }
        else {
            sessionActive = true
            true
        }
    }

    private suspend fun deactivateSession() = sessionLock.withLock {
        if (!sessionActive) return@withLock
        sessionActive = false
        catchingError {
            session.withValue { target -> promise(call(target, "deactivate")) {} }.await()
        }?.let { HarmonyLog.warn(Tag, "Failed to deactivate AVSession: ${it.message}") }
    }

    private suspend fun updatePlaybackState(
        stateCode: Int,
        position: Long,
        duration: Long,
        playMode: MediaPlayMode,
    ) {
        val failure = catchingError {
            session.withValue { target ->
                val playbackPosition = objectValue()
                put(playbackPosition, "elapsedTime", number(position.coerceAtLeast(0L).toDouble()))
                put(playbackPosition, "updateTime", number(DateEx.CurrentLong.toDouble()))

                val state = objectValue()
                put(state, "state", number(stateCode))
                put(state, "speed", number(1.0))
                put(state, "position", playbackPosition)
                if (duration > 0L) put(state, "duration", number(duration.toDouble()))
                put(state, "loopMode", number(resolveLoopMode(playMode)))

                promise(call(target, "setAVPlaybackState", state)) {}
            }.await()
        }
        if (failure != null) HarmonyLog.warn(Tag, "Failed to update AVPlaybackState: ${failure.message}")
    }

    private suspend fun startBackgroundRunning() = backgroundLock.withLock {
        if (released || backgroundRunning) return@withLock
        val failure = catchingError {
            withAbilityContext(context) { abilityContext ->
                val bgModule = loadArkExports(BackgroundTaskModule)
                val audioMode = property(property(bgModule, "BackgroundMode"), "AUDIO_PLAYBACK")
                promise(call(bgModule, "startBackgroundRunning", abilityContext, audioMode, resolve(wantAgent))) {}
            }.await()
        }
        if (failure != null) HarmonyLog.warn(Tag, "Failed to start audio background task: ${failure.message}")
        else backgroundRunning = true
    }

    private suspend fun stopBackgroundRunning() = backgroundLock.withLock {
        if (!backgroundRunning) return@withLock
        backgroundRunning = false
        catchingError {
            withAbilityContext(context) { abilityContext ->
                val bgModule = loadArkExports(BackgroundTaskModule)
                promise(call(bgModule, "stopBackgroundRunning", abilityContext)) {}
            }.await()
        }?.let { HarmonyLog.warn(Tag, "Failed to stop audio background task: ${it.message}") }
    }

    private suspend fun loadCoverPixelMap(path: String): ArkReference? {
        val localPath = resolveHarmonyLocalPath(path) ?: return null
        var sourceRef: ArkReference? = null
        return try {
            sourceRef = catchingNull {
                context.rawContext.withContext {
                    val imageModule = loadArkExports(ImageModule)
                    val source = nullable(call(imageModule, "createImageSource", string(localPath)))
                    source?.let(::retain)
                }
            }
            val source = sourceRef ?: return null
            catchingNull {
                source.withValue { target ->
                    promise(call(target, "createPixelMap")) { value -> value?.let(::retain) }
                }.await()
            }
        }
        finally {
            sourceRef?.let { ref ->
                catchingError { ref.withValue { target -> call(target, "release") } }
                ref.close()
            }
        }
    }

    private suspend fun loadFormattedLyric(uri: String?): String? {
        val path = uri?.takeIf { it.isNotBlank() }?.let(::resolveHarmonyLocalPath) ?: return null
        return Coroutines.io {
            catchingNull { File(path).readText() }?.let(::formatAvSessionLyric)
        }
    }

    private fun formatAvSessionLyric(raw: String): String? {
        val lrc = catchingNull { Lrc.parse(raw) } ?: return null
        if (lrc.isEmpty) return null

        val builder = StringBuilder()
        var bytes = 0
        for (item in lrc.lines) {
            val position = item.position.coerceAtLeast(0L)
            val minutes = (position / 60000L).toString().padStart(2, '0')
            val seconds = (position / 1000L % 60L).toString().padStart(2, '0')
            val centiseconds = (position % 1000L / 10L).toString().padStart(2, '0')
            val line = "[$minutes:$seconds.$centiseconds]${item.text}"
            val lineBytes = line.encodeToByteArray().size
            val separatorBytes = if (builder.isNotEmpty()) 1 else 0
            if (bytes + separatorBytes + lineBytes > MaxLyricBytes) break
            if (separatorBytes > 0) builder.append('\n')
            builder.append(line)
            bytes += separatorBytes + lineBytes
        }
        return builder.toString().ifEmpty { null }
    }

    private suspend fun prepareBackgroundForPlayback() {
        backgroundTarget.value = BackgroundTarget.Running
        startBackgroundRunning()
    }

    private suspend fun setLaunchAbility() {
        session.withValue { target ->
            promise(call(target, "setLaunchAbility", resolve(wantAgent))) {}
        }.await()
    }

    private fun registerSessionCallbacks() {
        session.withValue { target ->
            registerCommand(target, "play") {
                scope.launch {
                    prepareBackgroundForPlayback()
                    onPlay()
                }
            }
            registerCommand(target, "pause") { scope.launch { onPause() } }
            registerCommand(target, "stop") { scope.launch { onStop() } }
            registerCommand(target, "playNext") {
                scope.launch {
                    prepareBackgroundForPlayback()
                    onNext()
                }
            }
            registerCommand(target, "playPrevious") {
                scope.launch {
                    prepareBackgroundForPlayback()
                    onPrevious()
                }
            }
            registerCommand(target, "setLoopMode") {
                scope.launch {
                    onLoopMode()
                }
            }
            val seekHandler = function("onSeek", 1) { args ->
                val targetPosition = args.firstOrNull()?.let { catchingNull { readDouble(it).toLong() } }
                if (targetPosition != null && targetPosition >= 0L) scope.launch { onSeek(targetPosition) }
                null
            }
            call(target, "on", string("seek"), seekHandler)
        }
    }

    private fun HarmonyNapi.registerCommand(target: ArkValue, event: String, block: () -> Unit) {
        val callback = function("on_$event", 0) {
            block()
            null
        }
        call(target, "on", string(event), callback)
    }

    private fun resolveLoopMode(mode: MediaPlayMode): Int = when (mode) {
        MediaPlayMode.Order -> LoopModeList
        MediaPlayMode.Loop -> LoopModeSingle
        MediaPlayMode.Random -> LoopModeShuffle
    }

    companion object {
        private const val Tag = "RachelMusic"
        private const val MaxLyricBytes = 40960

        private val AVSessionModule = ArkModuleSource.System("@ohos.multimedia.avsession")
        private val BackgroundTaskModule = ArkModuleSource.System("@ohos.resourceschedule.backgroundTaskManager")
        private val WantAgentModule = ArkModuleSource.System("@ohos.app.ability.wantAgent")
        private val ImageModule = ArkModuleSource.System("@ohos.multimedia.image")

        private const val PlaybackStatePlay = 2
        private const val PlaybackStatePause = 3
        private const val PlaybackStateStop = 6

        private const val LoopModeSingle = 1
        private const val LoopModeList = 2
        private const val LoopModeShuffle = 3

        suspend fun create(
            scope: CoroutineScope,
            context: PlatformContextProvider,
            onPlay: suspend () -> Unit,
            onPause: suspend () -> Unit,
            onStop: suspend () -> Unit,
            onNext: suspend () -> Unit,
            onPrevious: suspend () -> Unit,
            onSeek: suspend (Long) -> Unit,
            onLoopMode: suspend () -> Unit,
        ): HarmonyAVSession? {
            val wantAgent = catchingNull { createWantAgent(context) } ?: return null
            val session = catchingNull { createSession(context) } ?: run {
                wantAgent.close()
                return null
            }
            val instance = HarmonyAVSession(scope, context, session, wantAgent, onPlay, onPause, onStop, onNext, onPrevious, onSeek, onLoopMode)
            return catchingNull {
                instance.registerSessionCallbacks()
                instance.setLaunchAbility()
                check(instance.activateSession()) { "Failed to activate AVSession" }
                instance.start()
                instance
            } ?: run {
                instance.release()
                null
            }
        }

        private suspend fun createWantAgent(context: PlatformContextProvider): ArkReference =
            withAbilityContext(context) { abilityContext ->
                val abilityInfo = property(abilityContext, "abilityInfo")
                val bundleName = readString(property(abilityInfo, "bundleName"))
                val abilityName = readString(property(abilityInfo, "name"))

                val wantAgentModule = loadArkExports(WantAgentModule)
                val want = objectValue()
                put(want, "bundleName", string(bundleName))
                put(want, "abilityName", string(abilityName))

                val operationType = property(property(wantAgentModule, "OperationType"), "START_ABILITY")
                val updateFlag = property(property(wantAgentModule, "WantAgentFlags"), "UPDATE_PRESENT_FLAG")

                val info = objectValue()
                put(info, "wants", array([want]))
                put(info, "actionType", operationType)
                put(info, "requestCode", number(0))
                put(info, "actionFlags", array([updateFlag]))

                promise(call(wantAgentModule, "getWantAgent", info)) { value ->
                    checkNotNull(value) { "WantAgent is null" }.let(::retain)
                }
            }.await()

        private suspend fun createSession(context: PlatformContextProvider): ArkReference =
            withAbilityContext(context) { abilityContext ->
                val avSession = loadArkExports(AVSessionModule)
                promise(call(avSession, "createAVSession", abilityContext, string("RachelMusic"), string("audio"))) { value ->
                    checkNotNull(value) { "AVSession is null" }.let(::retain)
                }
            }.await()

        private fun <T> withAbilityContext(context: PlatformContextProvider, block: HarmonyNapi.(ArkValue) -> T): T {
            val binding = checkNotNull(context.abilityBinding) { "No UIAbility is attached" }
            return context.withAbilityContext(binding, block)
        }
    }
}
