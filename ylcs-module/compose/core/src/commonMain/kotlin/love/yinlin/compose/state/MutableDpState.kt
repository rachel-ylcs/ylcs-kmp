package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.StateFactoryMarker
import androidx.compose.ui.unit.Dp

@Stable
interface MutableDpState : MutableState<Dp>

@Stable
private class DelegateDpState(initValue: Dp) : MutableDpState {
    val delegate = mutableFloatStateOf(initValue.value)

    override var value: Dp
        get() = Dp(delegate.value)
        set(initValue) { delegate.value = initValue.value }

    override fun component1(): Dp = value
    override fun component2(): (Dp) -> Unit = { value = it }
}

@StateFactoryMarker
fun mutableDpStateOf(value: Dp): MutableDpState = DelegateDpState(value)

@Composable
fun rememberValueState(value: Dp, vararg keys: Any?) = remember(*keys) { mutableDpStateOf(value) }

@Composable
inline fun rememberDpState(vararg keys: Any?, crossinline init: () -> Dp) = remember(*keys) { mutableDpStateOf(init()) }
