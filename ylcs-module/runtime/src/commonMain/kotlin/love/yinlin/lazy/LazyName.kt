package love.yinlin.lazy

import love.yinlin.concurrent.atomic
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

internal class LazyName<T : Any>(private val initializer: (String) -> T) : ReadOnlyProperty<Any?, T> {
    private val binding = atomic<Lazy<T>?>(null)

    override fun getValue(thisRef: Any?, property: KProperty<*>): T {
        binding.value?.let { return it.value }
        val candidate = lazy { initializer(property.name) }
        return (binding.compareAndExchange(null, candidate) ?: candidate).value
    }
}
