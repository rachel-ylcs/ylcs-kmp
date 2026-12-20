package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.StateFactoryMarker
import androidx.compose.ui.unit.IntOffset

@Stable
interface MutableIntOffsetState : MutableState<IntOffset>

@Stable
private class DelegateIntOffsetState(initValue: IntOffset) : MutableIntOffsetState {
    val delegate = mutableLongStateOf(initValue.packedValue)

    override var value: IntOffset
        get() = IntOffset(delegate.value)
        set(initValue) { delegate.value = initValue.packedValue }

    override fun component1(): IntOffset = value
    override fun component2(): (IntOffset) -> Unit = { value = it }
}

@StateFactoryMarker
fun mutableIntOffsetStateOf(value: IntOffset): MutableIntOffsetState = DelegateIntOffsetState(value)

@Composable
fun rememberValueState(value: IntOffset, vararg keys: Any?) = remember(*keys) { mutableIntOffsetStateOf(value) }

@Composable
inline fun rememberIntOffsetState(vararg keys: Any?, crossinline init: () -> IntOffset) = remember(*keys) { mutableIntOffsetStateOf(init()) }
