@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.foundation.compression

import kotlinx.cinterop.*
import platform.posix.RTLD_LOCAL
import platform.posix.RTLD_NOW
import platform.posix.dlclose
import platform.posix.dlopen
import platform.posix.dlsym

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
    // Keep resolved function pointers valid for the lifetime of the process.
    if (backend == null) dlclose(library)
    return backend
}

internal inline fun <reified T : CPointed> COpaquePointer.symbol(name: String): CPointer<T>? =
    dlsym(this, name)?.reinterpret()
