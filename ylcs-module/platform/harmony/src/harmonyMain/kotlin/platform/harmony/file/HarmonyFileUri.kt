@file:OptIn(ExperimentalForeignApi::class)
package platform.harmony.file

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.io.IOException
import love.yinlin.extension.cleaning
import platform.harmony.napi.HarmonyNapi
import platform.harmony.posix.F_DUPFD_CLOEXEC
import platform.harmony.posix.close
import platform.harmony.posix.fcntl
import platform.harmony.posix.posixErrno

enum class UriOpenMode {
    ReadOnly,
    ReadWriteTruncate,
}

/** 在当前 ArkTS 作用域内打开原始 URI，返回由调用方负责关闭的 Native 文件描述符。 */
fun HarmonyNapi.openUri(uri: String, mode: UriOpenMode): Int {
    val fs = module("@ohos.file.fs")
    val openMode = property(fs, "OpenMode")
    val flags = when (mode) {
        UriOpenMode.ReadOnly -> readInt(property(openMode, "READ_ONLY"))
        UriOpenMode.ReadWriteTruncate -> readInt(property(openMode, "READ_WRITE")) or readInt(property(openMode, "TRUNC"))
    }
    val file = call(fs, "openSync", string(uri), number(flags))
    var descriptor = -1

    return try {
        cleaning({
            descriptor = fcntl(readInt(property(file, "fd")), F_DUPFD_CLOEXEC, 0)
            if (descriptor < 0) throw IOException("Cannot duplicate the OpenHarmony file descriptor: errno=${posixErrno()}")
        }) {
            call(fs, "closeSync", file)
        }
        descriptor
    }
    catch (failure: Throwable) {
        if (descriptor >= 0) close(descriptor)
        throw failure
    }
}

/** 在当前 ArkTS 作用域内通过系统文件接口删除原始 URI。 */
fun HarmonyNapi.deleteUri(uri: String) {
    call(module("@ohos.file.fs"), "unlinkSync", string(uri))
}
