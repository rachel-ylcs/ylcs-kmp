package kotlinx.atomicfu.locks

import kotlinx.cinterop.CPointer
import platform.harmony.posix.CLOCK_MONOTONIC
import platform.harmony.posix.pthread_condattr_setclock
import platform.harmony.posix.pthread_condattr_t

internal actual val posixGetTimeClockId: Int
    get() = CLOCK_MONOTONIC

internal actual fun pthreadCondAttrSetClock(attr: CPointer<pthread_condattr_t>): Int =
    pthread_condattr_setclock(attr, CLOCK_MONOTONIC)
