package org.w3c.dom

@OptIn(ExperimentalWasmJsInterop::class)
external interface BatteryStatus : JsAny {
    val level: Double
    val charging: Boolean
    val dischargingTime: Double
}
