package love.yinlin.compose.image.decoder

import kotlinx.coroutines.await
import org.jetbrains.skiko.InternalSkikoApi
import org.jetbrains.skiko.wasm.awaitSkiko

internal actual object BitmapRuntime {
    @OptIn(ExperimentalWasmJsInterop::class, InternalSkikoApi::class)
    actual suspend fun await() {
        val _ = awaitSkiko.await()
    }
}
