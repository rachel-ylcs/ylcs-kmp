package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.StateFactoryMarker
import androidx.compose.ui.unit.DpOffset

@Stable
interface MutableDpOffsetState : MutableState<DpOffset>

@Stable
private class DelegateDpOffsetState(initValue: DpOffset) : MutableDpOffsetState {
    val delegate = mutableLongStateOf(initValue.packedValue)

    override var value: DpOffset
        get() = DpOffset(delegate.value)
        set(initValue) { delegate.value = initValue.packedValue }

    override fun component1(): DpOffset = value
    override fun component2(): (DpOffset) -> Unit = { value = it }
}

@StateFactoryMarker
fun mutableDpOffsetStateOf(value: DpOffset): MutableDpOffsetState = DelegateDpOffsetState(value)

@Composable
fun rememberValueState(value: DpOffset, vararg keys: Any?) = remember(*keys) { mutableDpOffsetStateOf(value) }

@Composable
inline fun rememberDpOffsetState(vararg keys: Any?, crossinline init: () -> DpOffset) = remember(*keys) { mutableDpOffsetStateOf(init()) }
