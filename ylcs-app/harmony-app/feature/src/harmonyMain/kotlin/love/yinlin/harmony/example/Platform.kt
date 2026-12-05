package love.yinlin.harmony.example

import kotlinx.cinterop.ExperimentalForeignApi
import love.yinlin.platform.platform
import platform.harmony.posix.getpid

@OptIn(ExperimentalForeignApi::class)
actual fun platformLabel(): String = "OpenHarmony ARM64 · ${platform.name} · PID ${getpid()}"
