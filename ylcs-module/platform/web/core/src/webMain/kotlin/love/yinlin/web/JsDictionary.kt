package love.yinlin.web

@OptIn(ExperimentalWasmJsInterop::class)
@JsDictionaryDsl
inline value class JsDictionary internal constructor(internal val value: JsAny) {
    operator fun set(name: String, value: JsAny?) = this.value.setMember(name, value)
    operator fun set(name: String, value: String) { this[name] = stringValue(value) }
    operator fun set(name: String, value: Boolean) { this[name] = booleanValue(value) }
    operator fun set(name: String, value: Int) { this[name] = value.toDouble() }
    operator fun set(name: String, value: Double) { this[name] = numberValue(value) }

    fun dictionary(name: String, block: JsDictionary.() -> Unit) { this[name] = jsDictionary(block) }
    fun array(name: String, block: JsArguments.() -> Unit) { this[name] = jsArguments(block) }
}
