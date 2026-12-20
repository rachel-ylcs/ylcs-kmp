package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.StateFactoryMarker
import androidx.compose.ui.graphics.Color

@Stable
interface MutableColorState : MutableState<Color>

@Stable
private class DelegateColorState(initValue: Color) : MutableColorState {
    val delegate = mutableLongStateOf(initValue.value.toLong())

    override var value: Color
        get() = Color(delegate.value)
        set(initValue) { delegate.value = initValue.value.toLong() }

    override fun component1(): Color = value
    override fun component2(): (Color) -> Unit = { value = it }
}

@StateFactoryMarker
fun mutableColorStateOf(value: Color): MutableColorState = DelegateColorState(value)

@Composable
fun rememberValueState(value: Color, vararg keys: Any?) = remember(*keys) { mutableColorStateOf(value) }

@Composable
inline fun rememberColorState(vararg keys: Any?, crossinline init: () -> Color) = remember(*keys) { mutableColorStateOf(init()) }
