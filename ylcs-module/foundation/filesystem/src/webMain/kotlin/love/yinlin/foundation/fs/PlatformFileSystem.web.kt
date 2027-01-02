package love.yinlin.foundation.fs

import kotlinx.coroutines.await
import kotlinx.io.RawSink
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.catchingError
import love.yinlin.foundation.PlatformContext
import love.yinlin.io.WebFileSink
import love.yinlin.lang.then
import love.yinlin.web.browser.Browser
import love.yinlin.web.browser.openOpfs
import love.yinlin.web.browser.storageManager
import love.yinlin.web.browser.supportsOpfs
import org.w3c.filesystem.FileSystemDirectoryHandle

@OptIn(ExperimentalWasmJsInterop::class)
actual object PlatformFileSystem {
    private val isWin32 by lazy { Browser.navigator?.platform?.startsWith("win", true) == true }

    actual val PathSeparator: Char = '/'

    actual val LineSeparator: String = if (isWin32) "\r\n" else "\n"

    internal actual fun buildFile(uri: String): File = WebFile.from(uri)

    internal actual fun buildFile(parent: File, vararg parts: String): File = WebFile.from(([parent.path] + parts).filter { it.isNotEmpty() }.joinToString("/"))

    actual fun appPath(context: PlatformContext, appName: String): File = File("$PathSeparator$appName")

    actual fun dataPath(context: PlatformContext, appName: String): File = File("$PathSeparator$appName${PathSeparator}data")

    actual fun cachePath(context: PlatformContext, appName: String): File = File("$PathSeparator$appName${PathSeparator}cache${PathSeparator}temp")

    actual fun getCurrentDirectory(): File? = null

    actual fun setCurrentDirectory(path: File): Boolean = false

    internal suspend fun openOPFS(): FileSystemDirectoryHandle {
        val storage = Browser.navigator?.storageManager
        check(storage != null && storage.supportsOpfs()) { "OPFS requires a supported browser and a secure context" }
        return storage.openOpfs().await()
    }

    internal actual fun manageFileSink(sink: RawSink) {
        (sink as? WebFileSink)?.deferCommit()
    }

    internal actual suspend fun awaitFileSinkClosed(sink: RawSink, failure: Throwable?) {
        if (sink !is WebFileSink) return

        catchingError {
            Coroutines.wait {
                if (failure == null) sink.commit() else sink.abort()
                sink.awaitClosed()
            }
        }?.then { e ->
            if (failure == null) throw e
            if (failure !== e) failure.addSuppressed(e)
        }
    }
}
