package love.yinlin.verification.kar

import kotlinx.cinterop.ExperimentalForeignApi
import love.yinlin.verification.kar.posix.probePosixPid

@OptIn(ExperimentalForeignApi::class)
actual fun probeValue(): Int = probePosixPid()
