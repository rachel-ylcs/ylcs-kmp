package love.yinlin.platform.harmony.core

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi

@ExperimentalForeignApi
class HarmonySurfaceWindow internal constructor(internal val handle: COpaquePointer) {
    fun <T> withNativeHandle(block: (COpaquePointer) -> T): T = block(handle)
}
