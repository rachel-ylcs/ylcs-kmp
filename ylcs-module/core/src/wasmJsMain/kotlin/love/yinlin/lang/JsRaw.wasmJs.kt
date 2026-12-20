@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.lang

import kotlin.js.get

actual inline val Boolean.raw: JsBoolean get() = this.toJsBoolean()
actual inline val Double.raw: JsNumber get() = this.toJsNumber()
actual inline val Long.raw: JsBigInt get() = this.toJsBigInt()
actual inline val String.raw: JsString get() = this.toJsString()

actual inline val JsBoolean.cast: Boolean get() = this.toBoolean()
actual inline val JsNumber.cast: Double get() = this.toDouble()
actual inline val JsBigInt.cast: Long get() = this.toLong()
actual inline val JsString.cast: String get() = this.toString()

actual inline fun <reified T : JsAny, reified R> JsArray<out JsAny>.asArray(block: (T) -> R): Array<R> = Array(this.length) { block(this[it] as T) }
actual val JsArray<JsString>.asArray: Array<String> get() = Array(this.length) { this[it]?.toString() ?: "" }

actual fun jsArrayOf(vararg value: JsAny): JsArray<JsAny> {
    val arr = JsArray<JsAny>()
    for (index in value.indices) arr[index] = value[index]
    return arr
}

actual inline fun <T, R : JsAny> jsArrayOf(vararg value: T, block: (T) -> R): JsArray<JsAny> {
    val dst = JsArray<JsAny>()
    for (index in value.indices) dst[index] = block(value[index])
    return dst
}
