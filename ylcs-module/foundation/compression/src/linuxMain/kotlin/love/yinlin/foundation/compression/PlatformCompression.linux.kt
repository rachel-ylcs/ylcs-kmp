@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.compression

import kotlinx.cinterop.*
import love.yinlin.foundation.compression.brotli.LinuxBrotli
import love.yinlin.foundation.compression.lz4.LinuxLz4
import love.yinlin.foundation.compression.snappy.LinuxSnappy
import love.yinlin.foundation.compression.xz.LinuxXz
import love.yinlin.foundation.compression.zstandard.LinuxZstandard
import platform.posix.*

internal actual fun platformCompression(format: PlatformCompressionFormat): PlatformCompression? = when (format) {
    PlatformCompressionFormat.Lz4 -> LinuxLz4.system
    PlatformCompressionFormat.Snappy -> LinuxSnappy.system
    PlatformCompressionFormat.Zstandard -> LinuxZstandard.system
    PlatformCompressionFormat.Brotli -> LinuxBrotli.system
    PlatformCompressionFormat.Xz -> LinuxXz.system
}

internal inline fun <T> loadLinuxCompression(soname: String, bind: (COpaquePointer) -> T?): T? {
    val library = dlopen(soname, RTLD_NOW or RTLD_LOCAL) ?: return null
    val backend = bind(library)
    if (backend == null) dlclose(library)
    return backend
}

internal inline fun <reified T : CPointed> COpaquePointer.symbol(name: String): CPointer<T>? = dlsym(this, name)?.reinterpret()
