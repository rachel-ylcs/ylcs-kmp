@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.lang

actual inline val Boolean.raw: JsBoolean get() = this
actual inline val Double.raw: JsNumber get() = this
actual inline val Long.raw: JsBigInt get() = this
actual inline val String.raw: JsString get() = this

actual inline val JsBoolean.cast: Boolean get() = this
actual inline val JsNumber.cast: Double get() = this
actual inline val JsBigInt.cast: Long get() = this
actual inline val JsString.cast: String get() = this

actual inline fun <reified T : JsAny, reified R> JsArray<out JsAny>.asArray(block: (T) -> R): Array<R> = Array(this.length) { block(this[it] as T) }
actual val JsArray<JsString>.asArray: Array<String> get() = this

actual fun jsArrayOf(vararg value: JsAny): JsArray<JsAny> = arrayOf(*value)

actual inline fun <T, R : JsAny> jsArrayOf(vararg value: T, block: (T) -> R): JsArray<JsAny> = Array(value.size) { block(value[it]) }
