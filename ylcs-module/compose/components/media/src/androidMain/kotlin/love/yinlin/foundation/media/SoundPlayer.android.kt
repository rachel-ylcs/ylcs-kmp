package love.yinlin.foundation.media

import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.ui.util.fastMap
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.catching
import love.yinlin.lang.then
import love.yinlin.foundation.fs.File

actual class SoundPlayer {
    private var caches: List<Int> = []
    private val pool = SoundPool.Builder()
        .setMaxStreams(16)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()

    actual suspend fun loadFromByteArray(data: List<ByteArray>) { }

    actual suspend fun loadFromPath(data: List<File>) {
        catching {
            caches = Coroutines.io {
                data.fastMap { path ->
                    pool.setOnLoadCompleteListener(null)
                    Coroutines.sync { future ->
                        pool.setOnLoadCompleteListener { _, sampleId, status ->
                            if (status == 0) future.send(sampleId)
                            else future.send()
                        }
                        pool.load(path.path, 1)
                    }!!
                }
            }
        }
    }

    actual fun play(index: Int) {
        caches.getOrNull(index)?.then { soundId ->
            pool.play(soundId, 1f, 1f, 1, 0, 1f)
        }
    }

    actual fun release() {
        for (soundId in caches) {
            pool.stop(soundId)
            pool.unload(soundId)
        }
        pool.release()
    }
}
