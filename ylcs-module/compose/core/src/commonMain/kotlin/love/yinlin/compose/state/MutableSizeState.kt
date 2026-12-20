package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.StateFactoryMarker
import androidx.compose.ui.geometry.Size

@Stable
interface MutableSizeState : MutableState<Size>

@Stable
private class DelegateSizeState(initValue: Size) : MutableSizeState {
    val delegate = mutableLongStateOf(initValue.packedValue)

    override var value: Size
        get() = Size(delegate.value)
        set(initValue) { delegate.value = initValue.packedValue }

    override fun component1(): Size = value
    override fun component2(): (Size) -> Unit = { value = it }
}

@StateFactoryMarker
fun mutableSizeStateOf(value: Size): MutableSizeState = DelegateSizeState(value)

@Composable
fun rememberValueState(value: Size, vararg keys: Any?) = remember(*keys) { mutableSizeStateOf(value) }

@Composable
inline fun rememberSizeState(vararg keys: Any?, crossinline init: () -> Size) = remember(*keys) { mutableSizeStateOf(init()) }
