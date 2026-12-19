@file:OptIn(ExperimentalContracts::class)
package love.yinlin.exception

import love.yinlin.extension.then
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.coroutines.cancellation.CancellationException

/**
 * 无视异常
 */
inline fun catching(block: () -> Unit) {
    contract {
        callsInPlace(block, InvocationKind.AT_MOST_ONCE)
    }
    try { block() }
    catch (e: CancellationException) { throw e }
    catch (_: Throwable) { }
}

/**
 * 返回异常
 */
inline fun catchingError(block: () -> Unit): Throwable? {
    contract {
        callsInPlace(block, InvocationKind.AT_MOST_ONCE)
    }
    return try {
        block()
        null
    }
    catch (e: CancellationException) { throw e }
    catch (e: Throwable) { e }
}

/**
 * 无视异常, 返回 null
 */
inline fun <R> catchingNull(block: () -> R): R? {
    contract {
        callsInPlace(block, InvocationKind.AT_MOST_ONCE)
    }
    return try { block() }
    catch (e: CancellationException) { throw e }
    catch (_: Throwable) { null }
}

/**
 * 无视异常, 返回默认值
 */
inline fun <R> catchingDefault(default: R, block: () -> R): R {
    contract {
        callsInPlace(block, InvocationKind.AT_MOST_ONCE)
    }
    return try { block() }
    catch (e: CancellationException) { throw e }
    catch (_: Throwable) { default }
}

/**
 * 无视异常, 返回默认值
 */
inline fun <R> catchingDefault(default: (Throwable) -> R, block: () -> R): R {
    contract {
        callsInPlace(block, InvocationKind.AT_MOST_ONCE)
    }
    return try { block() }
    catch (e: CancellationException) { throw e }
    catch (e: Throwable) { default(e) }
}

/**
 * 清理
 */
inline fun <R> cleaning(block: () -> R, clean: () -> Unit): R {
    contract {
        callsInPlace(block, InvocationKind.EXACTLY_ONCE)
        callsInPlace(clean, InvocationKind.EXACTLY_ONCE)
    }

    return try { block() }
    finally { clean() }
}

/**
 * 转发异常
 */
inline fun <R, E : Throwable> throwing(transform: (Throwable) -> E, block: () -> R): R {
    contract {
        callsInPlace(block, InvocationKind.EXACTLY_ONCE)
        callsInPlace(transform, InvocationKind.AT_MOST_ONCE)
    }

    return try { block() }
    catch (e: CancellationException) { throw e }
    catch (e: Throwable) { throw transform(e) }
}

/**
 * 重抛异常
 */
inline fun <R> throwClean(block: () -> R, clean: () -> Unit): R {
    contract {
        callsInPlace(block, InvocationKind.EXACTLY_ONCE)
        callsInPlace(clean, InvocationKind.AT_MOST_ONCE)
    }

    return try { block() }
    catch (error: Throwable) {
        clean()
        throw error
    }
}

/**
 * 合并异常
 */
inline fun <R> throwSuppressed(block: () -> R, clean: () -> Unit): R {
    contract {
        callsInPlace(block, InvocationKind.EXACTLY_ONCE)
        callsInPlace(clean, InvocationKind.AT_MOST_ONCE)
    }

    return try { block() }
    catch (error: Throwable) {
        try { clean() }
        catch (cleanup: Throwable) {
            if (error !== cleanup) error.addSuppressed(cleanup)
        }
        throw error
    }
}

/**
 * 聚合合并异常
 */
inline fun <E> throwAggregationSuppressed(items: Iterable<E>, block: (E) -> Unit) {
    var failure: Throwable? = null
    for (item in items) {
        try {
            block(item)
        }
        catch (error: Throwable) {
            val previous = failure
            if (previous == null) failure = error
            else if (previous !== error) previous.addSuppressed(error)
        }
    }
    failure?.then { throw it }
}

/**
 * 聚合合并异常
 */
inline fun <E> throwAggregationSuppressed(items: Array<E>, block: (E) -> Unit) {
    var failure: Throwable? = null
    for (item in items) {
        try {
            block(item)
        }
        catch (error: Throwable) {
            val previous = failure
            if (previous == null) failure = error
            else if (previous !== error) previous.addSuppressed(error)
        }
    }
    failure?.then { throw it }
}

/**
 * 聚合合并异常
 */
inline fun <E> throwAggregationSuppressedClear(items: MutableList<E>, block: (E) -> Unit) {
    var failure: Throwable? = null
    for (item in items) {
        try {
            block(item)
        }
        catch (error: Throwable) {
            val previous = failure
            if (previous == null) failure = error
            else if (previous !== error) previous.addSuppressed(error)
        }
    }
    items.clear()
    failure?.then { throw it }
}
