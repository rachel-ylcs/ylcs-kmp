package androidx.collection.internal

import kotlinx.cinterop.Arena
import kotlinx.cinterop.alloc
import kotlinx.cinterop.ptr
import platform.harmony.posix.pthread_mutex_destroy
import platform.harmony.posix.pthread_mutex_init
import platform.harmony.posix.pthread_mutex_lock
import platform.harmony.posix.pthread_mutex_t
import platform.harmony.posix.pthread_mutex_unlock
import platform.harmony.posix.pthread_mutexattr_destroy
import platform.harmony.posix.pthread_mutexattr_init
import platform.harmony.posix.pthread_mutexattr_settype
import platform.harmony.posix.pthread_mutexattr_t

internal actual class LockImpl {
    private val arena = Arena()
    private val attr: pthread_mutexattr_t = arena.alloc()
    private val mutex: pthread_mutex_t = arena.alloc()

    init {
        pthread_mutexattr_init(attr.ptr)
        pthread_mutexattr_settype(attr.ptr, PTHREAD_MUTEX_RECURSIVE)
        pthread_mutex_init(mutex.ptr, attr.ptr)
    }

    internal actual fun lock() {
        pthread_mutex_lock(mutex.ptr)
    }

    internal actual fun unlock() {
        pthread_mutex_unlock(mutex.ptr)
    }

    internal actual fun destroy() {
        pthread_mutex_destroy(mutex.ptr)
        pthread_mutexattr_destroy(attr.ptr)
        arena.clear()
    }
}
