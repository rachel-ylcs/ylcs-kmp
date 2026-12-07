package love.yinlin.compose.ui.node

import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.currentValueOf
import kotlinx.coroutines.DisposableHandle
import love.yinlin.compose.LocalHarmonyMemoryPressure

internal actual fun registerBlurMemoryCallback(node: CompositionLocalConsumerModifierNode, onTrim: () -> Unit): DisposableHandle =
    node.currentValueOf(LocalHarmonyMemoryPressure)?.invoke(onTrim) ?: DisposableHandle { }
