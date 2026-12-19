package love.yinlin.lazy

import kotlinx.coroutines.sync.Mutex
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

internal class LazyProvider<T : Any>(val initializer: () -> T?) : ReadOnlyProperty<Any?, T?> {
    private var cache: T? = null
    private val mutex = Mutex()

    override fun getValue(thisRef: Any?, property: KProperty<*>): T? {
        if (cache == null) {
            if (mutex.tryLock()) {
                val newValue = initializer()
                if (newValue != null) cache = newValue
                mutex.unlock()
            }
        }
        return cache
    }
}
