@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.browser

import love.yinlin.web.call
import love.yinlin.web.hasMethod
import love.yinlin.web.jsDictionary
import love.yinlin.web.member
import org.w3c.dom.*
import org.w3c.filesystem.*
import org.w3c.gpu.GPU
import kotlin.js.*

private fun yieldTask(scheduler: Scheduler): Promise<JsAny?> = js("scheduler.yield()")

fun StorageManager.supportsOpfs(): Boolean = hasMethod("getDirectory")
fun StorageManager.openOpfs(): Promise<FileSystemDirectoryHandle> = getDirectory()
val Navigator.webGpu get() = member("gpu")?.unsafeCast<GPU>()
val Navigator.storageManager get() = member("storage")?.unsafeCast<StorageManager>()
val Navigator.userAgentData get() = member("userAgentData")?.unsafeCast<UserAgentData>()

fun Navigator.requestBattery(): Promise<BatteryStatus>? = if (hasMethod("getBattery")) call("getBattery")?.unsafeCast<Promise<BatteryStatus>>() else null
fun Scheduler.yieldToBrowser(): Promise<JsAny?> = yieldTask(this)
fun Permissions.query(name: String): Promise<PermissionStatus> = query(jsDictionary { this["name"] = name })
