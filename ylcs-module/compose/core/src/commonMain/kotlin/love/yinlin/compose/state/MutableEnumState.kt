package love.yinlin.compose.state

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.StateFactoryMarker
import love.yinlin.enums.enum

@Stable
interface MutableEnumState<E : Enum<E>> : MutableState<E>

@Stable
@StateFactoryMarker
inline fun <reified E : Enum<E>> mutableEnumStateOf(initValue: E): MutableEnumState<E> = object : MutableEnumState<E> {
    val delegate = mutableIntStateOf(initValue.ordinal)

    override var value: E
        get() = enum(delegate.value)
        set(initValue) { delegate.value = initValue.ordinal }

    override fun component1(): E = value

    override fun component2(): (E) -> Unit = { value = it }
}
