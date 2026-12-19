package love.yinlin.concurrent

/**
 * 原子对象
 */
interface Atomic<T> {
    var value: T
    fun exchange(update: T): T
    fun compareAndSet(expect: T, update: T): Boolean
    fun compareAndExchange(expect: T, update: T): T
    fun incrementAndGet(): T
    fun decrementAndGet(): T
}
