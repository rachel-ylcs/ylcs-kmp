package love.yinlin.compose.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisallowComposableCalls
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import love.yinlin.extension.throwAggregationSuppressed

internal fun platformViewCleanup(vararg actions: () -> Unit) {
    throwAggregationSuppressed(actions) { it.invoke() }
}

@Composable
fun <S : PlatformViewStateOwner> rememberPlatformViewState(factory: @DisallowComposableCalls () -> S): S = remember { OwnedPlatformViewState(factory()) }.state

@Composable
fun <V : Any, P : Any> PlatformViewHost(state: BasicPlatformViewState<V, P>, parameters: P, modifier: Modifier = Modifier) {
    state.Render(parameters, modifier)
}
