package love.yinlin.lazy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.reflect.KProperty

class LazyStateReference<T : Any> : BaseLazyReference<T> {
    private var mValue: T? by mutableStateOf(null)
    override val isInit: Boolean get() = mValue != null
    override fun init(value: T) {
        if (mValue == null) mValue = value
    }
    override fun getValue(thisRef: Any?, property: KProperty<*>): T = mValue!!
}
