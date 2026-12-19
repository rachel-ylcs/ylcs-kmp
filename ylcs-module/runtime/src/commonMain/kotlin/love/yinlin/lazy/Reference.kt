package love.yinlin.lazy

import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

class Reference<T>(var value: T) : ReadWriteProperty<Any?, T> {
    override operator fun getValue(thisRef: Any?, property: KProperty<*>): T = value
    override operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T) { this.value = value }
}
