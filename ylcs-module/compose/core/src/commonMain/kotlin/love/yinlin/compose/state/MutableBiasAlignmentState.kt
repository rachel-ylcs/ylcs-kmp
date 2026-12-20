package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.StateFactoryMarker
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.util.packFloats
import androidx.compose.ui.util.unpackFloat1
import androidx.compose.ui.util.unpackFloat2

@Stable
interface MutableBiasAlignmentState : MutableState<BiasAlignment>

@Stable
private class DelegateBiasAlignmentState(initValue: BiasAlignment) : MutableBiasAlignmentState {
    val delegate = mutableLongStateOf(packFloats(initValue.horizontalBias, initValue.verticalBias))

    override var value: BiasAlignment
        get() = delegate.value.let { BiasAlignment(unpackFloat1(it), unpackFloat2(it)) }
        set(initValue) { delegate.value = packFloats(initValue.horizontalBias, initValue.verticalBias) }

    override fun component1(): BiasAlignment = value
    override fun component2(): (BiasAlignment) -> Unit = { value = it }
}

@StateFactoryMarker
fun mutableBiasAlignmentStateOf(value: BiasAlignment): MutableBiasAlignmentState = DelegateBiasAlignmentState(value)

@Composable
fun rememberValueState(value: BiasAlignment, vararg keys: Any?) = remember(*keys) { mutableBiasAlignmentStateOf(value) }

@Composable
inline fun rememberBiasAlignmentState(vararg keys: Any?, crossinline init: () -> BiasAlignment) = remember(*keys) { mutableBiasAlignmentStateOf(init()) }
