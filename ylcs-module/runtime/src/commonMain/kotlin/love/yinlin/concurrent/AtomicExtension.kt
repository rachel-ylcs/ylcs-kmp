@file:Suppress("NOTHING_TO_INLINE")
package love.yinlin.concurrent

inline fun atomic(value: Boolean): Atomic<Boolean> = AtomicBoolean(value)
inline fun atomic(value: Int): Atomic<Int> = AtomicInt(value)
inline fun atomic(value: Long): Atomic<Long> = AtomicLong(value)
inline fun atomic(value: String): Atomic<String> = AtomicString(value)
inline fun <T> atomic(value: T): Atomic<T> = AtomicValue(value)
