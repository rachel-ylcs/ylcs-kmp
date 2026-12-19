@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.native.resources

import kotlinx.cinterop.*
import love.yinlin.platform.native.resources.cinterop.rachel_resources_find

object NativeResources {
    fun read(path: String): NativeResourceView? {
        if ('\u0000' in path) return null
        return memScoped {
            val size = alloc<IntVar>()
            val pointer = rachel_resources_find(path, size.ptr)
            if (pointer != null) NativeResourceView(size.value, pointer) else null
        }
    }

    fun readBytes(path: String): ByteArray? = read(path)?.bytes
}
