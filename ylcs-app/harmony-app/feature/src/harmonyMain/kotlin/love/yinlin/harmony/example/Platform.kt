package love.yinlin.harmony.example

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.posix.getpid

@OptIn(ExperimentalForeignApi::class)
actual fun platformLabel(): String = "OpenHarmony ARM64 · PID ${getpid()}"
