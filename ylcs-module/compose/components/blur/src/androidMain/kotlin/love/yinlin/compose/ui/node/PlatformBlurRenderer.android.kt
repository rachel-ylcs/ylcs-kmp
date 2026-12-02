package love.yinlin.compose.ui.node

import android.os.Build
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

internal actual fun createBlurGrain(node: CompositionLocalConsumerModifierNode): BlurGrain = AndroidBlurGrain()

internal actual fun DrawScope.supportsBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && drawContext.canvas.nativeCanvas.isHardwareAccelerated

internal actual fun needsBlurInvalidationWorkaround(): Boolean = Build.VERSION.SDK_INT == Build.VERSION_CODES.S

internal actual fun BlurSourceNode.observeBlurWindow(): Job? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null

    val window = currentValueOf(LocalWindowInfo)

    return coroutineScope.launch {
        snapshotFlow { window.isWindowFocused to window.containerSize }.drop(1).collect { invalidateCapture() }
    }
}

internal actual fun registerBlurMemoryCallback(node: CompositionLocalConsumerModifierNode, onTrim: () -> Unit): DisposableHandle {
    val context = node.currentValueOf(LocalContext).applicationContext
    val callback = BlurMemoryCallback(onTrim)

    context.registerComponentCallbacks(callback)

    return DisposableHandle { context.unregisterComponentCallbacks(callback) }
}
