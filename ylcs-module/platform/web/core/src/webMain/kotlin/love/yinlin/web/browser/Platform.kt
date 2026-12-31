@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.browser

import love.yinlin.web.hasMethod
import love.yinlin.web.jsDictionary
import love.yinlin.web.member
import org.w3c.dom.*
import org.w3c.filesystem.*
import org.w3c.gpu.GPU
import org.w3c.performance.Performance
import kotlin.js.*

fun StorageManager.supportsOpfs(): Boolean = hasMethod("getDirectory")
fun StorageManager.openOpfs(): Promise<FileSystemDirectoryHandle> = opfs(this)

/** Limited-availability capabilities are resolved in the current realm on each access. */
val Browser.scheduler: Scheduler? get() = this["scheduler"]?.unsafeCast<Scheduler>()
val Browser.navigation: Navigation? get() = this["navigation"]?.unsafeCast<Navigation>()
val Browser.cookieStore: CookieStore? get() = this["cookieStore"]?.unsafeCast<CookieStore>()
val Browser.performance: Performance? get() = this["performance"]?.unsafeCast<Performance>()
val Navigator.webGpu: GPU? get() = member("gpu")?.unsafeCast<GPU>()
val Navigator.storageManager: StorageManager? get() = member("storage")?.unsafeCast<StorageManager>()

fun Scheduler.yieldToBrowser(): Promise<JsAny?> = yieldTask(this)

fun Permissions.query(name: String): Promise<PermissionStatus> = query(jsDictionary { this["name"] = name })

private fun opfs(storage: StorageManager): Promise<FileSystemDirectoryHandle> = js("storage.getDirectory()")
private fun yieldTask(scheduler: Scheduler): Promise<JsAny?> = js("scheduler.yield()")
