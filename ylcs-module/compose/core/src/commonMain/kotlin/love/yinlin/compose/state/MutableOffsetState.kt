package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.StateFactoryMarker
import androidx.compose.ui.geometry.Offset

@Stable
interface MutableOffsetState : MutableState<Offset>

@Stable
private class DelegateOffsetState(initValue: Offset) : MutableOffsetState {
    val delegate = mutableLongStateOf(initValue.packedValue)

    override var value: Offset
        get() = Offset(delegate.value)
        set(initValue) { delegate.value = initValue.packedValue }

    override fun component1(): Offset = value
    override fun component2(): (Offset) -> Unit = { value = it }
}

@StateFactoryMarker
fun mutableOffsetStateOf(value: Offset): MutableOffsetState = DelegateOffsetState(value)

@Composable
fun rememberValueState(value: Offset, vararg keys: Any?) = remember(*keys) { mutableOffsetStateOf(value) }

@Composable
inline fun rememberOffsetState(vararg keys: Any?, crossinline init: () -> Offset) = remember(*keys) { mutableOffsetStateOf(init()) }
