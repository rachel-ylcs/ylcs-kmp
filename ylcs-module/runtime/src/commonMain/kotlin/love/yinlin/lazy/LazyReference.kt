package love.yinlin.lazy

import kotlin.reflect.KProperty

class LazyReference<T : Any> : BaseLazyReference<T> {
    private lateinit var mValue: T
    override val isInit: Boolean get() = ::mValue.isInitialized
    override fun init(value: T) {
        if (!::mValue.isInitialized) mValue = value
    }
    override fun getValue(thisRef: Any?, property: KProperty<*>): T = mValue
}
