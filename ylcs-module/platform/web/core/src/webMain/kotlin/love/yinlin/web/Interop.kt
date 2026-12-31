@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web

import love.yinlin.enums.enum
import kotlin.js.*

val jsGlobal: JsAny get() = globalObject()

fun jsBigInt(value: String): JsAny = bigInt(value)
fun jsSymbol(description: String): JsAny = symbol(description)

/** Distinguishes a missing property, explicit undefined, null, and a non-null value in any JavaScript realm. */
enum class MemberState { Missing, Undefined, Null, Value }

fun JsAny.memberState(name: String): MemberState = enum(propertyState(this, name))

fun JsAny.member(name: String): JsAny? = getMember(this, name)
fun JsAny.member(key: JsAny): JsAny? = getKey(this, key)
fun JsAny.setMember(name: String, value: JsAny?) = setProperty(this, name, value)
fun JsAny.setMember(key: JsAny, value: JsAny?) = setKey(this, key, value)
fun JsAny.deleteMember(name: String): Boolean = deleteProperty(this, name)
fun JsAny.hasMember(name: String): Boolean = hasProperty(this, name)
fun JsAny.hasMethod(name: String): Boolean = isMethod(this, name)

/** Preserves the receiver for Web IDL methods and JavaScript built-ins. */
fun JsAny.call(name: String): JsAny? = callZero(this, name)
fun JsAny.call(name: String, arguments: JsArguments.() -> Unit): JsAny? = callMethod(this, name, jsArguments(arguments))
fun JsAny.call(key: JsAny, arguments: JsArguments.() -> Unit = {}): JsAny? = callKey(this, key, jsArguments(arguments))
fun JsAny.invokeJs(receiver: JsAny? = null, arguments: JsArguments.() -> Unit = {}): JsAny? = applyFunction(this, receiver, jsArguments(arguments))
fun JsAny.construct(arguments: JsArguments.() -> Unit = {}): JsAny = constructObject(this, jsArguments(arguments))

/** Retains exact argument order and lets Web IDL distinguish omitted, undefined and null. */
class JsArguments internal constructor(internal val value: JsArray<JsAny?>) {
    fun add(value: JsAny?) = push(value)
    fun add(value: String) = push(stringValue(value))
    fun add(value: Boolean) = push(booleanValue(value))
    fun add(value: Int) = push(numberValue(value.toDouble()))
    fun add(value: Double) = push(numberValue(value))
    fun undefined() = pushUndefined(value)

    private fun push(argument: JsAny?) = pushValue(value, argument)
}

@DslMarker
annotation class JsDictionaryDsl

/** A Web IDL options object. A prototype-free object also accepts "__proto__" as a data key. */
@JsDictionaryDsl
class JsDictionary internal constructor(internal val value: JsAny) {
    operator fun set(name: String, value: JsAny?) = this.value.setMember(name, value)
    operator fun set(name: String, value: String) { this[name] = stringValue(value) }
    operator fun set(name: String, value: Boolean) { this[name] = booleanValue(value) }
    operator fun set(name: String, value: Int) { this[name] = value.toDouble() }
    operator fun set(name: String, value: Double) { this[name] = numberValue(value) }

    fun dictionary(name: String, block: JsDictionary.() -> Unit) { this[name] = jsDictionary(block) }
    fun array(name: String, block: JsArguments.() -> Unit) { this[name] = jsArguments(block) }
}

fun jsDictionary(block: JsDictionary.() -> Unit = {}): JsAny = JsDictionary(dictionaryObject()).apply(block).value
fun jsArguments(block: JsArguments.() -> Unit = {}): JsArray<JsAny?> = JsArguments(emptyArguments()).apply(block).value

/** Retain the returned JS function when a browser API matches callbacks by identity. */
fun jsCallback(block: (receiver: JsAny?, arguments: JsArray<JsAny?>) -> JsAny?): JsAny = functionObject(block)
fun jsVoidCallback(block: (receiver: JsAny?, arguments: JsArray<JsAny?>) -> Unit): JsAny = voidFunctionObject(block)

fun JsAny.stringOrNull(): String? = readString(this)
fun JsAny.booleanOrNull(): Boolean? = readBoolean(this)?.let(::unboxBoolean)
fun JsAny.numberOrNull(): Double? = readNumber(this)?.let(::unboxNumber)

private fun getMember(target: JsAny, name: String): JsAny? = js("{ const value = target[name]; return value == null ? null : value; }")
private fun getKey(target: JsAny, key: JsAny): JsAny? = js("{ const value = target[key]; return value == null ? null : value; }")
private fun setProperty(target: JsAny, name: String, value: JsAny?): Unit = js("{ if (!Reflect.set(target, name, value)) throw new TypeError('Cannot set ' + name); }")
private fun setKey(target: JsAny, key: JsAny, value: JsAny?): Unit = js("{ if (!Reflect.set(target, key, value)) throw new TypeError('Cannot set property'); }")
private fun deleteProperty(target: JsAny, name: String): Boolean = js("Reflect.deleteProperty(target, name)")
private fun hasProperty(target: JsAny, name: String): Boolean = js("name in Object(target)")
private fun isMethod(target: JsAny, name: String): Boolean = js("typeof target[name] === 'function'")
private fun propertyState(target: JsAny, name: String): Int = js("""
    {
        if (!(name in Object(target))) return 0;
        const value = target[name];
        return value === undefined ? 1 : value === null ? 2 : 3;
    }
""")

private fun callZero(target: JsAny, name: String): JsAny? = js("{ const value = target[name](); return value == null ? null : value; }")
private fun callMethod(target: JsAny, name: String, args: JsArray<JsAny?>): JsAny? = callKey(target, stringValue(name), args)
private fun callKey(target: JsAny, key: JsAny, args: JsArray<JsAny?>): JsAny? = js("{ const value = Reflect.apply(target[key], target, args); return value == null ? null : value; }")
private fun applyFunction(callable: JsAny, receiver: JsAny?, args: JsArray<JsAny?>): JsAny? = js("{ const value = Reflect.apply(callable, receiver, args); return value == null ? null : value; }")
private fun constructObject(constructor: JsAny, args: JsArray<JsAny?>): JsAny = js("Reflect.construct(constructor, args)")
private fun functionObject(block: (JsAny?, JsArray<JsAny?>) -> JsAny?): JsAny = js("(function () { 'use strict'; return block(this == null ? null : this, Array.from(arguments)); })")
private fun voidFunctionObject(block: (JsAny?, JsArray<JsAny?>) -> Unit): JsAny = js("(function () { 'use strict'; block(this == null ? null : this, Array.from(arguments)); })")
private fun globalObject(): JsAny = js("globalThis")
private fun bigInt(value: String): JsAny = js("BigInt(value)")
private fun symbol(description: String): JsAny = js("Symbol(description)")
private fun emptyArguments(): JsArray<JsAny?> = js("[]")
private fun pushValue(target: JsArray<JsAny?>, value: JsAny?): Unit = js("{ target.push(value); }")
private fun pushUndefined(target: JsArray<JsAny?>): Unit = js("{ target.push(undefined); }")
private fun dictionaryObject(): JsAny = js("Object.create(null)")
private fun stringValue(value: String): JsAny = js("value")
private fun booleanValue(value: Boolean): JsAny = js("value")
private fun numberValue(value: Double): JsAny = js("value")
private fun readString(value: JsAny): String? = js("typeof value === 'string' ? value : null")
private fun readBoolean(value: JsAny): JsAny? = js("typeof value === 'boolean' ? value : null")
private fun readNumber(value: JsAny): JsAny? = js("typeof value === 'number' ? value : null")
private fun unboxBoolean(value: JsAny): Boolean = js("value")
private fun unboxNumber(value: JsAny): Double = js("value")
