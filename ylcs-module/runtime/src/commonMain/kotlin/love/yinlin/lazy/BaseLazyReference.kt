package love.yinlin.lazy

import kotlin.properties.ReadOnlyProperty

interface BaseLazyReference<T : Any> : ReadOnlyProperty<Any?, T> {
    val isInit: Boolean
    fun init(value: T)
}
