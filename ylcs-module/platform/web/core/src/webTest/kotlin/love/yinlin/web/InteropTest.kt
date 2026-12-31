@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web

import love.yinlin.web.binary.*
import org.khronos.webgl.*
import kotlin.js.*
import kotlin.test.*

class InteropTest {
    @Test
    fun preservesMissingUndefinedNullAndPrimitiveValues() {
        val values = jsArguments {
            add(null)
            undefined()
            add(false)
            add(0)
            add("")
        }
        assertEquals(MemberState.Null, values.memberState("0"))
        assertEquals(MemberState.Undefined, values.memberState("1"))
        assertEquals(MemberState.Missing, values.memberState("5"))
        assertEquals(false, values.member("2")?.booleanOrNull())
        assertEquals(0.0, values.member("3")?.numberOrNull())
        assertEquals("", values.member("4")?.stringOrNull())
    }

    @Test
    fun appliesMethodsWithTheirReceiverAndAcceptsSymbolKeys() {
        val value = jsDictionary { this["value"] = 23 }
        value.setMember("read", jsCallback { receiver, _ -> receiver?.member("value") })
        assertEquals(23.0, value.call("read")?.numberOrNull())
        val symbol = jsSymbol("test")
        value.setMember(symbol, jsCallback { _, arguments -> arguments.member("0") })
        assertEquals("argument", value.call(symbol) { add("argument") }?.stringOrNull())
        assertTrue(value.deleteMember("read"))
        assertFalse(value.hasMethod("read"))
    }

    @Test
    fun constructsWithPositionalArguments() {
        val date = dateConstructor().construct { add(0) }
        assertEquals("1970-01-01T00:00:00.000Z", date.call("toISOString")?.stringOrNull())
        val dictionary = jsDictionary { this["__proto__"] = "literal" }
        assertEquals("literal", dictionary.member("__proto__")?.stringOrNull())
    }

    @Test
    fun typedArrayViewPreservesOffsetAndEndian() {
        val buffer = ArrayBuffer(8)
        val bytes = Int8Array(buffer, 2, 4)
        bytes[0] = (-128).toByte()
        assertEquals(128, Uint8Array(buffer)[2].toInt() and 0xff)
        val view = DataView(buffer, 2, 4)
        view.setInt16(0, 0x1234, littleEndian = true)
        assertEquals(0x34, bytes[0].toInt())
        assertEquals(0x1234, view.getInt16(0, littleEndian = true).toInt())
        assertEquals(0x3412, view.getInt16(0, littleEndian = false).toInt())
    }

    @Test
    fun growsResizableBuffersInPlace() {
        val buffer = resizableArrayBuffer(2, 6)
        assertTrue(buffer.resizable)
        val bytes = Uint8Array(buffer)
        buffer.resize(6)
        assertEquals(6, buffer.byteLength)
        assertEquals(6, bytes.length)
    }
}

private fun dateConstructor(): JsAny = js("Date")
