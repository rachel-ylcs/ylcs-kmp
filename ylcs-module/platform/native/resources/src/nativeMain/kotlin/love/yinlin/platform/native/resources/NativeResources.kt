@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.native.resources

import kotlinx.cinterop.*
import love.yinlin.platform.native.resources.cinterop.rachel_resources_find
import love.yinlin.platform.native.resources.cinterop.rachel_resources_init

object NativeResources {
    fun init() {
        val status = rachel_resources_init()
        check(status == 0) { "Failed to initialize Native resources (code $status)" }
    }

    fun read(path: String): NativeResourceView? {
        if ('\u0000' in path) return null
        return memScoped {
            val size = alloc<IntVar>()
            val pointer = rachel_resources_find(path, size.ptr)
            check(size.value >= 0) { "Call NativeResources.init() before reading this resource: $path" }
            if (pointer != null) NativeResourceView(size.value, pointer) else null
        }
    }

    fun readBytes(path: String): ByteArray? = read(path)?.bytes
}
