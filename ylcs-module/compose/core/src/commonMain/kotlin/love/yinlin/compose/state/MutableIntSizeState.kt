package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.StateFactoryMarker
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.unpackInt1
import androidx.compose.ui.util.unpackInt2

@Stable
interface MutableIntSizeState : MutableState<IntSize>

@Stable
@GoogleCreativeConsistencyAPI
private class DelegateIntSizeState(initValue: IntSize) : MutableIntSizeState {
    val delegate = mutableLongStateOf(initValue.packedValue)

    override var value: IntSize
        get() = delegate.value.let { IntSize(unpackInt1(it), unpackInt2(it)) }
        set(initValue) { delegate.value = initValue.packedValue }

    override fun component1(): IntSize = value
    override fun component2(): (IntSize) -> Unit = { value = it }
}

@StateFactoryMarker
@GoogleCreativeConsistencyAPI
fun mutableIntSizeStateOf(value: IntSize): MutableIntSizeState = DelegateIntSizeState(value)

@Composable
fun rememberValueState(value: IntSize, vararg keys: Any?) = remember(*keys) { mutableIntSizeStateOf(value) }

@Composable
inline fun rememberIntSizeState(vararg keys: Any?, crossinline init: () -> IntSize) = remember(*keys) { mutableIntSizeStateOf(init()) }
