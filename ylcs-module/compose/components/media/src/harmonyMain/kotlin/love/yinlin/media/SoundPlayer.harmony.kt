@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.media

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.coroutines.Coroutines
import love.yinlin.extension.catchingNull
import love.yinlin.extension.cleaning
import love.yinlin.fs.File
import love.yinlin.platform.harmony.core.HarmonyAVPlayer.AudioUsage
import love.yinlin.platform.harmony.core.HarmonyAVPlayer.State

actual class SoundPlayer actual constructor() {
    private var sounds: List<HarmonyAVPlayer> = []
    private val pending = mutableSetOf<HarmonyAVPlayer>()
    private var generation = 0L
    private var closed = false

    actual suspend fun loadFromByteArray(data: List<ByteArray>) { }

    actual suspend fun loadFromPath(data: List<File>) = Coroutines.mainImmediate {
        if (closed) return@mainImmediate
        val request = ++generation
        pending.forEach(HarmonyAVPlayer::close)
        pending.clear()
        val staged: MutableList<HarmonyAVPlayer> = []
        var retained = false

        cleaning({
            for (file in data) {
                checkRequest(request)
                val player = HarmonyAVPlayer(AudioUsage.Game)
                pending += player
                staged += player
                player.prepare(file.path, localFile = true)
            }
            checkRequest(request)
            val previous = sounds
            sounds = staged
            retained = true
            previous.forEach(HarmonyAVPlayer::close)
        }) {
            pending.removeAll(staged.toSet())
            if (!retained) staged.forEach(HarmonyAVPlayer::close)
        }
    }

    private suspend fun checkRequest(request: Long) {
        currentCoroutineContext().ensureActive()
        if (closed || request != generation) throw CancellationException("音效加载已被替换")
    }

    actual fun play(index: Int) = Coroutines.dispatchUI {
        val sound = sounds.getOrNull(index)
        if (!closed && sound != null) {
            catchingNull {
                when (sound.state()) {
                    State.Playing -> sound.seek(0L)
                    State.Paused -> {
                        sound.seek(0L)
                        sound.play()
                    }
                    State.Prepared, State.Completed -> sound.play()
                    else -> Unit
                }
            }
        }
    }

    actual fun release() = Coroutines.dispatchUI {
        if (!closed) {
            closed = true
            generation++
            pending.forEach(HarmonyAVPlayer::close)
            pending.clear()
            sounds.forEach(HarmonyAVPlayer::close)
            sounds = []
        }
    }
}
