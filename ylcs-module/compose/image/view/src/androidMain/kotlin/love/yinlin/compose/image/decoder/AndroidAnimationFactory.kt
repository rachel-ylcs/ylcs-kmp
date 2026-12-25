package love.yinlin.compose.image.decoder

import android.graphics.drawable.AnimatedImageDrawable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import love.yinlin.compose.image.data.ImageAnimationData
import love.yinlin.coroutines.Coroutines
import love.yinlin.compose.image.core.AndroidDrawableDecoder

internal object AndroidAnimationFactory {
    private val decodes = Semaphore(4)

    suspend fun create(animation: ImageAnimationData): AnimatedImageDrawable = decodes.withPermit {
        Coroutines.cpu {
            currentCoroutineContext().ensureActive()
            AndroidDrawableDecoder.decode(animation.bytes, animation.size, animation.repeatCount)
        }
    }

}
