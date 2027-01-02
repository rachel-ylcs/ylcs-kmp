package love.yinlin.web

@OptIn(ExperimentalWasmJsInterop::class)
inline value class JsArguments internal constructor(internal val value: JsArray<JsAny?>) {
    fun add(value: JsAny?) = push(value)
    fun add(value: String) = push(stringValue(value))
    fun add(value: Boolean) = push(booleanValue(value))
    fun add(value: Int) = push(numberValue(value.toDouble()))
    fun add(value: Double) = push(numberValue(value))
    fun undefined() = pushUndefined(value)

    private fun push(argument: JsAny?) = pushValue(value, argument)
}
