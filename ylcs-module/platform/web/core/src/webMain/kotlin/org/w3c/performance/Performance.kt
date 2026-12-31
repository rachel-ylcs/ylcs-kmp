@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.performance

import kotlin.js.*

external interface PerformanceEntry : JsAny {
    val name: String
    val entryType: String
    val startTime: Double
    val duration: Double
}
