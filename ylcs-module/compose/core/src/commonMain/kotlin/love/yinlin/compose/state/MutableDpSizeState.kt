package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.StateFactoryMarker
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.packFloats
import androidx.compose.ui.util.unpackFloat1
import androidx.compose.ui.util.unpackFloat2

@Stable
interface MutableDpSizeState : MutableState<DpSize>

@Stable
@GoogleCreativeConsistencyAPI
private class DelegateDpSizeState(initValue: DpSize) : MutableDpSizeState {
    val delegate = mutableLongStateOf(packFloats(initValue.width.value, initValue.height.value))

    override var value: DpSize
        get() = delegate.value.let { DpSize(unpackFloat1(it).dp, unpackFloat2(it).dp) }
        set(initValue) { delegate.value = packFloats(initValue.width.value, initValue.height.value) }

    override fun component1(): DpSize = value
    override fun component2(): (DpSize) -> Unit = { value = it }
}

@StateFactoryMarker
@GoogleCreativeConsistencyAPI
fun mutableDpSizeStateOf(value: DpSize): MutableDpSizeState = DelegateDpSizeState(value)

@Composable
fun rememberValueState(value: DpSize, vararg keys: Any?) = remember(*keys) { mutableDpSizeStateOf(value) }

@Composable
inline fun rememberDpSizeState(vararg keys: Any?, crossinline init: () -> DpSize) = remember(*keys) { mutableDpSizeStateOf(init()) }
