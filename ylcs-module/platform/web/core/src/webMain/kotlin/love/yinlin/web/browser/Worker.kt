@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.browser

import love.yinlin.web.jsDictionary
import org.w3c.dom.Worker
import org.w3c.dom.WorkerOptions
import kotlin.js.*

fun moduleWorker(scriptUrl: String, name: String? = null): Worker =
    Worker(scriptUrl, jsDictionary {
        this["type"] = "module"
        if (name != null) this["name"] = name
    }.unsafeCast<WorkerOptions>())
