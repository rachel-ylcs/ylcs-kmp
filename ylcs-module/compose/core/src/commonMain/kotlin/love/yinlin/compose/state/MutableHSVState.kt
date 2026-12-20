package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.StateFactoryMarker
import love.yinlin.compose.graphics.HSV

@Stable
interface MutableHSVState : MutableState<HSV>

@Stable
private class DelegateHSVState(initValue: HSV) : MutableHSVState {
    val delegate = mutableLongStateOf(initValue.packedValue)

    override var value: HSV
        get() = HSV(delegate.value)
        set(initValue) { delegate.value = initValue.packedValue }

    override fun component1(): HSV = value
    override fun component2(): (HSV) -> Unit = { value = it }
}

@StateFactoryMarker
fun mutableHSVStateOf(value: HSV): MutableHSVState = DelegateHSVState(value)

@Composable
fun rememberValueState(value: HSV, vararg keys: Any?) = remember(*keys) { mutableHSVStateOf(value) }

@Composable
inline fun rememberHSVState(vararg keys: Any?, crossinline init: () -> HSV) = remember(*keys) { mutableHSVStateOf(init()) }
