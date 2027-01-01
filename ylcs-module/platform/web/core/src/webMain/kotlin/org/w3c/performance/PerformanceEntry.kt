package org.w3c.performance

import kotlin.js.*

@OptIn(ExperimentalWasmJsInterop::class)
external interface PerformanceEntry : JsAny {
    val name: String
    val entryType: String
    val startTime: Double
    val duration: Double
}
