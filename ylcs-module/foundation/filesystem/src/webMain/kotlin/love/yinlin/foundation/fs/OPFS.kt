@file:OptIn(ExperimentalWasmJsInterop::class)
@file:Suppress("unused")
package love.yinlin.foundation.fs

import love.yinlin.web.browser.Browser
import love.yinlin.web.browser.openOpfs
import love.yinlin.web.browser.storageManager
import love.yinlin.web.browser.supportsOpfs
import org.w3c.dom.Navigator
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.Promise

val Navigator.storage: StorageManager get() = storageManager ?: error("StorageManager is unavailable")

internal fun openOpfs(): Promise<FileSystemDirectoryHandle> {
    val storage = Browser.navigator?.storageManager
    check(storage != null && storage.supportsOpfs()) { "OPFS requires a supported browser and a secure context" }
    return storage.openOpfs()
}
