package love.yinlin.tpl.douyin.vm

import kotlin.math.floor

/**
 * JS 动态值工具函数
 *
 * VM 内部用 [Any]? 表示 JS 值：
 * - number  -> Int（32位，对应 JS 位运算）/ Long / Double
 * - string  -> String
 * - boolean -> Boolean
 * - array   -> MutableList<Any?>
 * - object  -> JsObject
 * - function-> JsFunc（VM 函数）/ 宿主函数（lambda）
 * - null / undefined -> null（用 JsUndefined 单例区分 undefined）
 */

fun jsTypeOf(v: Any?): String = when (v) {
    null, JsUndefined -> "undefined"
    is Boolean -> "boolean"
    is Int, is Long, is Double, is Float -> "number"
    is String -> "string"
    is JsFunc -> "function"
    is HostFn -> "function"
    else -> "object"
}

fun jsTruthy(v: Any?): Boolean = when (v) {
    null, JsUndefined -> false
    is Boolean -> v
    is Int -> v != 0
    is Long -> v != 0L
    is Double -> v != 0.0
    is String -> v.isNotEmpty()
    else -> true
}

/** JS 宽松相等（==），签名场景够用。 */
fun jsEq(a: Any?, b: Any?): Boolean {
    if (a === b) return true
    if (a == null || a === JsUndefined) return b == null || b === JsUndefined
    if (b == null || b === JsUndefined) return false
    if (a is Number && b is Number) return a.toDouble() == b.toDouble()
    if (a is Number && b is String) return a.toDouble() == (b.toDoubleOrNull() ?: return false)
    if (b is Number && a is String) return b.toDouble() == (a.toDoubleOrNull() ?: return false)
    if (a is Boolean || b is Boolean) return jsToNumber(a) == jsToNumber(b)
    return a == b
}

fun jsStrictEq(a: Any?, b: Any?): Boolean {
    if (a == null || a === JsUndefined) return b == null || b === JsUndefined
    if (b == null || b === JsUndefined) return false
    if (a is Number && b is Number) return a.toDouble() == b.toDouble()
    if (a::class != b::class) return false
    return a == b
}

fun jsToNumber(v: Any?): Double = when (v) {
    null, JsUndefined -> Double.NaN
    is Boolean -> if (v) 1.0 else 0.0
    is Number -> v.toDouble()
    is String -> v.toDoubleOrNull() ?: Double.NaN
    else -> Double.NaN
}

fun jsToInt32(v: Any?): Int = when (v) {
    is Int -> v
    is Long -> v.toInt()
    is Double -> if (v.isNaN() || v.isInfinite()) 0 else (v.toLong() and 0xFFFFFFFFL).toInt()
    is Boolean -> if (v) 1 else 0
    is String -> jsToInt32((v.toDoubleOrNull() ?: 0.0))
    else -> 0
}

fun jsAnd(a: Any?, b: Any?): Int = jsToInt32(a) and jsToInt32(b)
fun jsOr(a: Any?, b: Any?): Int = jsToInt32(a) or jsToInt32(b)
fun jsXor(a: Any?, b: Any?): Int = jsToInt32(a) xor jsToInt32(b)
fun jsShl(a: Any?, b: Any?): Int = jsToInt32(a) shl (jsToInt32(b) and 31)
fun jsShr(a: Any?, b: Any?): Int = jsToInt32(a) shr (jsToInt32(b) and 31)

fun jsUshr(a: Any?, b: Any?): Long = (jsToInt32(a).toLong() and 0xFFFFFFFFL) ushr (jsToInt32(b) and 31)

fun jsAdd(a: Any?, b: Any?): Any {
    if (a is String || b is String) {
        return jsToString(a) + jsToString(b)
    }
    return jsToNumber(a) + jsToNumber(b)
}

fun jsSub(a: Any?, b: Any?): Double = jsToNumber(a) - jsToNumber(b)
fun jsMul(a: Any?, b: Any?): Double = jsToNumber(a) * jsToNumber(b)
fun jsDiv(a: Any?, b: Any?): Double = jsToNumber(a) / jsToNumber(b)
fun jsMod(a: Any?, b: Any?): Double = jsToNumber(a) % jsToNumber(b)

fun jsToString(v: Any?): String = when (v) {
    null -> "null"
    JsUndefined -> "undefined"
    is String -> v
    is Boolean -> if (v) "true" else "false"
    is Double -> if (v == floor(v) && !v.isInfinite()) v.toLong().toString() else v.toString()
    is Int -> v.toString()
    is Long -> v.toString()
    is JsObject -> "[object Object]"
    is MutableList<*> -> v.joinToString(",")
    else -> v.toString()
}

fun jsInstanceof(obj: Any?, ctor: Any?): Boolean {
    return obj is JsFunc || obj is HostFn
}

fun jsJsonStringify(v: Any?): String {
    fun enc(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) sb.append("\\u").append(c.code.toString(16).padStart(4, '0')) else sb.append(c)
            }
        }
        return sb.toString()
    }
    fun go(x: Any?, depth: Int): String {
        if (depth > 50) return "null"
        return when (x) {
            null, JsUndefined -> "null"
            is Boolean -> if (x) "true" else "false"
            is Int -> x.toString()
            is Long -> x.toString()
            is Double -> if (x.isFinite()) (if (x == floor(x)) x.toLong().toString() else x.toString()) else "null"
            is String -> "\"" + enc(x) + "\""
            is JsObject -> {
                val items = x.props.entries.filter { it.value != null && it.value !== JsUndefined }
                    .joinToString(",") { "\"" + enc(it.key) + "\":" + go(it.value, depth + 1) }
                "{$items}"
            }
            is MutableList<*> -> "[" + x.joinToString(",") { go(it, depth + 1) } + "]"
            is HostFn, is JsFunc -> "null"
            else -> "null"
        }
    }
    return go(v, 0)
}
