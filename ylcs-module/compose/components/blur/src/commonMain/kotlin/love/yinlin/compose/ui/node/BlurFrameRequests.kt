package love.yinlin.compose.ui.node

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

internal class BlurFrameRequests(scope: CoroutineScope, onFrame: () -> Unit) {
    private val pending = Channel<Unit>(Channel.CONFLATED)
    private val observer = Snapshot.registerApplyObserver { _, _ -> request() }
    private val consumer = scope.launch {
        for (_: Unit in pending) {
            withFrameNanos { }
            val _ = pending.tryReceive()
            onFrame()
        }
    }

    fun request() {
        val _ = pending.trySend(Unit)
    }

    fun close() {
        observer.dispose()
        consumer.cancel()
        pending.cancel()
    }
}
