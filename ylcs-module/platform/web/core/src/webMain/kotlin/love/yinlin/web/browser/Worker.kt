package love.yinlin.web.browser

import love.yinlin.web.jsDictionary
import org.w3c.dom.Worker
import org.w3c.dom.WorkerOptions
import kotlin.js.*

@OptIn(ExperimentalWasmJsInterop::class)
fun moduleWorker(scriptUrl: String, name: String? = null): Worker {
    val options = jsDictionary {
        this["type"] = "module"
        if (name != null) this["name"] = name
    }.unsafeCast<WorkerOptions>()
    return Worker(scriptUrl, options)
}
