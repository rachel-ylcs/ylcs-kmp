@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.extension

import love.yinlin.encoding.convert
import org.khronos.webgl.Int8Array
import org.khronos.webgl.toByteArray
import org.khronos.webgl.toInt8Array
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class TestJsCore {
    inline fun <reified T1, reified T2> assertTypes() = assertEquals<KClass<*>>(T1::class, T2::class, "${T1::class.simpleName} <-> ${T2::class.simpleName}")

    @Test
    fun testClassType() {
        // Js 类型与 Kotlin 类型映射关系
        assertTypes<JsAny, Any>()
        assertTypes<JsBoolean, Boolean>()
        assertTypes<JsNumber, Double>()
        assertTypes<JsBigInt, Long>()
        assertTypes<String, JsString>()
        assertTypes<JsArray<JsString>, Array<String>>()
        assertTypes<JsException, Throwable>()
        assertTypes<JsPromiseError, Throwable>()
    }

    @Test
    fun testJsArrayOf() {
        val arr1 = jsArrayOf(0.0.raw, "Alice".raw, false.raw)
        assertContentEquals([0.0.raw, "Alice".raw, false.raw], arr1.toArray())

        val arr2 = jsArrayOf(2, 3.0, 5L)
        assertContentEquals([2.0.raw, 3.0.raw, 5.0.raw], arr2.toArray())

        val arr3 = jsArrayOf("hello", "world")
        assertContentEquals(["hello".raw, "world".raw], arr3.toArray())

        val arr4 = jsArrayOf("hello".convert(), "world".convert()) { it.toInt8Array() }
        assertContentEquals(["hello", "world"], arr4.asArray { v: Int8Array -> v.toByteArray().convert() })
    }
}
