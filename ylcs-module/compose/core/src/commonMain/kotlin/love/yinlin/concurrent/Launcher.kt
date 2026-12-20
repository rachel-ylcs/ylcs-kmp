package love.yinlin.concurrent

import androidx.compose.runtime.Stable

@Stable
data class Launcher(@PublishedApi internal val value: Atomic<Boolean> = atomic(false)) {
    inline operator fun invoke(update: () -> Unit = {}, init: () -> Unit) {
        if (value.compareAndSet(expect = false, update = true)) init()
        else update()
    }
}
