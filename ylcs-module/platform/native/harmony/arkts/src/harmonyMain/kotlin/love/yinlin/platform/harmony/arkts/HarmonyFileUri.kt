package love.yinlin.platform.harmony.arkts

import love.yinlin.platform.harmony.core.HarmonyFileDescriptor
import love.yinlin.platform.harmony.napi.HarmonyNapi

private val FileModule = ArkModuleSource.System("@ohos.file.fs")
private val FileUriModule = ArkModuleSource.System("@ohos.file.fileuri")

enum class UriOpenMode {
    ReadOnly,
    ReadWriteTruncate,
}

fun HarmonyNapi.openUri(uri: String, mode: UriOpenMode): HarmonyFileDescriptor {
    val fs = loadArkExports(FileModule)
    val openMode = property(fs, "OpenMode")
    val flags = when (mode) {
        UriOpenMode.ReadOnly -> readInt(property(openMode, "READ_ONLY"))
        UriOpenMode.ReadWriteTruncate -> readInt(property(openMode, "READ_WRITE")) or readInt(property(openMode, "TRUNC"))
    }
    val file = call(fs, "openSync", string(uri), number(flags))
    var descriptor: HarmonyFileDescriptor? = null

    return try {
        try {
            descriptor = HarmonyFileDescriptor.duplicate(readInt(property(file, "fd")))
        }
        finally { call(fs, "closeSync", file) }
        checkNotNull(descriptor)
    }
    catch (failure: Throwable) {
        try { descriptor?.close() }
        catch (cleanup: Throwable) {
            if (failure !== cleanup) failure.addSuppressed(cleanup)
        }
        throw failure
    }
}

fun HarmonyNapi.deleteUri(uri: String) {
    call(loadArkExports(FileModule), "unlinkSync", string(uri))
}

fun HarmonyNapi.fileUriFromPath(path: String): String = readString(call(loadArkExports(FileUriModule), "getUriFromPath", string(path)))
