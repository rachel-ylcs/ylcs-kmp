@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.media

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import love.yinlin.concurrent.atomic
import love.yinlin.coroutines.Coroutines
import love.yinlin.coroutines.mainImmediateContext
import love.yinlin.foundation.PlatformContext
import love.yinlin.fs.File
import love.yinlin.platform.harmony.core.HarmonyAVPlayer.AudioUsage

internal class HarmonyAudioPlayer(context: PlatformContext, onEndListener: () -> Unit) : AudioPlayer(context, onEndListener) {
    private val scope = CoroutineScope(SupervisorJob() + mainImmediateContext)
    private val initialized = atomic(false)
    private val released = atomic(false)
    private val snapshot = atomic(HarmonyPlaybackState())
    private val playback = HarmonyPlayback(
        scope = scope,
        usage = AudioUsage.Music,
        onChanged = { snapshot.value = it },
        onEnded = { if (!released.value) onEndListener() }
    )

    override val isInit: Boolean get() = initialized.value && !released.value
    override val isPlaying: Boolean get() = isInit && snapshot.value.playing
    override val position: Long get() = if (isInit) snapshot.value.position else 0L
    override val duration: Long get() = if (isInit) snapshot.value.duration else 0L

    override suspend fun init() = Coroutines.mainImmediate {
        if (!released.value) initialized.value = true
    }

    override suspend fun load(path: File, playing: Boolean) = Coroutines.mainImmediate {
        if (released.value) return@mainImmediate
        check(isInit) { "AudioPlayer 尚未初始化" }
        playback.load(path.path, playing, localFile = true)
    }

    private fun command(action: HarmonyPlayback.() -> Unit) = Coroutines.dispatchUI {
        if (isInit) playback.action()
    }

    override fun play() = command { play() }
    override fun pause() = command { pause() }
    override fun stop() = command { stop() }
    override fun seekTo(position: Long) = command { seek(position) }

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        Coroutines.dispatchUI {
            playback.close()
            scope.cancel()
        }
    }
}

actual fun buildAudioPlayer(context: PlatformContext, onEndListener: () -> Unit): AudioPlayer = HarmonyAudioPlayer(context, onEndListener)
