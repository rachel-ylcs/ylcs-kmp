package love.yinlin.foundation.fs

import love.yinlin.web.collectIterator
import kotlin.js.*

@OptIn(ExperimentalWasmJsInterop::class)
fun <R : JsAny?> awaitEnumIterator(value: JsAny): Promise<JsArray<R>> = collectIterator(value)
