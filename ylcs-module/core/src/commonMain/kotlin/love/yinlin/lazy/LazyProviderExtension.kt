package love.yinlin.lazy

import kotlin.properties.ReadOnlyProperty

/**
 * 与 [lazy] 不同的是 [lazyProvider] 在接受到 null 后不会固化, 直到接受到非空数据后缓存
 */
fun <T : Any> lazyProvider(initializer: () -> T?): ReadOnlyProperty<Any?, T?> = LazyProvider(initializer)
