@file:OptIn(ExperimentalWasmJsInterop::class)
@file:Suppress("RedundantNullableReturnType", "UNUSED_PARAMETER")
package love.yinlin.web

import love.yinlin.enums.enum
import kotlin.js.*

internal fun getMember(target: JsAny, name: String): JsAny? = js("{ const value = target[name]; return value == null ? null : value; }")
internal fun getKey(target: JsAny, key: JsAny): JsAny? = js("{ const value = target[key]; return value == null ? null : value; }")
internal fun setProperty(target: JsAny, name: String, value: JsAny?): Unit = js("{ if (!Reflect.set(target, name, value)) throw new TypeError('Cannot set ' + name); }")
internal fun setKey(target: JsAny, key: JsAny, value: JsAny?): Unit = js("{ if (!Reflect.set(target, key, value)) throw new TypeError('Cannot set property'); }")
internal fun deleteProperty(target: JsAny, name: String): Boolean = js("Reflect.deleteProperty(target, name)")
internal fun hasProperty(target: JsAny, name: String): Boolean = js("name in Object(target)")
internal fun isMethod(target: JsAny, name: String): Boolean = js("typeof target[name] === 'function'")
internal fun propertyState(target: JsAny, name: String): Int = js("""
    {
        if (!(name in Object(target))) return 0;
        const value = target[name];
        return value === undefined ? 1 : value === null ? 2 : 3;
    }
""")
internal fun callZero(target: JsAny, name: String): JsAny? = js("{ const value = target[name](); return value == null ? null : value; }")
internal fun callMethod(target: JsAny, name: String, args: JsArray<JsAny?>): JsAny? = callKey(target, stringValue(name), args)
internal fun callKey(target: JsAny, key: JsAny, args: JsArray<JsAny?>): JsAny? = js("{ const value = Reflect.apply(target[key], target, args); return value == null ? null : value; }")
internal fun applyFunction(callable: JsAny, receiver: JsAny?, args: JsArray<JsAny?>): JsAny? = js("{ const value = Reflect.apply(callable, receiver, args); return value == null ? null : value; }")
internal fun constructObject(constructor: JsAny, args: JsArray<JsAny?>): JsAny = js("Reflect.construct(constructor, args)")
internal fun functionObject(block: (JsAny?, JsArray<JsAny?>) -> JsAny?): JsAny = js("(function () { 'use strict'; return block(this == null ? null : this, Array.from(arguments)); })")
internal fun voidFunctionObject(block: (JsAny?, JsArray<JsAny?>) -> Unit): JsAny = js("(function () { 'use strict'; block(this == null ? null : this, Array.from(arguments)); })")
internal fun globalObject(): JsAny = js("globalThis")
internal fun bigInt(value: String): JsAny = js("BigInt(value)")
internal fun symbol(description: String): JsAny = js("Symbol(description)")
internal fun emptyArguments(): JsArray<JsAny?> = js("[]")
internal fun pushValue(target: JsArray<JsAny?>, value: JsAny?): Unit = js("{ target.push(value); }")
internal fun pushUndefined(target: JsArray<JsAny?>): Unit = js("{ target.push(undefined); }")
internal fun dictionaryObject(): JsAny = js("Object.create(null)")
internal fun stringValue(value: String): JsAny = js("value")
internal fun booleanValue(value: Boolean): JsAny = js("value")
internal fun numberValue(value: Double): JsAny = js("value")
internal fun readString(value: JsAny): String? = js("typeof value === 'string' ? value : null")
internal fun readBoolean(value: JsAny): JsAny? = js("typeof value === 'boolean' ? value : null")
internal fun readNumber(value: JsAny): JsAny? = js("typeof value === 'number' ? value : null")
internal fun unboxBoolean(value: JsAny): Boolean = js("value")
internal fun unboxNumber(value: JsAny): Double = js("value")

val jsGlobal: JsAny get() = globalObject()

fun jsBigInt(value: String): JsAny = bigInt(value)
fun jsSymbol(description: String): JsAny = symbol(description)

fun JsAny.memberState(name: String): MemberState = enum(propertyState(this, name))

fun JsAny.member(name: String): JsAny? = getMember(this, name)
fun JsAny.member(key: JsAny): JsAny? = getKey(this, key)
fun JsAny.setMember(name: String, value: JsAny?) = setProperty(this, name, value)
fun JsAny.setMember(key: JsAny, value: JsAny?) = setKey(this, key, value)
fun JsAny.deleteMember(name: String): Boolean = deleteProperty(this, name)
fun JsAny.hasMember(name: String): Boolean = hasProperty(this, name)
fun JsAny.hasMethod(name: String): Boolean = isMethod(this, name)

fun JsAny.call(name: String): JsAny? = callZero(this, name)
fun JsAny.call(name: String, arguments: JsArguments.() -> Unit): JsAny? = callMethod(this, name, jsArguments(arguments))
fun JsAny.call(key: JsAny, arguments: JsArguments.() -> Unit = {}): JsAny? = callKey(this, key, jsArguments(arguments))
fun JsAny.invokeJs(receiver: JsAny? = null, arguments: JsArguments.() -> Unit = {}): JsAny? = applyFunction(this, receiver, jsArguments(arguments))
fun JsAny.construct(arguments: JsArguments.() -> Unit = {}): JsAny = constructObject(this, jsArguments(arguments))

fun jsDictionary(block: JsDictionary.() -> Unit = {}): JsAny = JsDictionary(dictionaryObject()).apply(block).value
fun jsArguments(block: JsArguments.() -> Unit = {}): JsArray<JsAny?> = JsArguments(emptyArguments()).apply(block).value

fun jsCallback(block: (receiver: JsAny?, arguments: JsArray<JsAny?>) -> JsAny?): JsAny = functionObject(block)
fun jsVoidCallback(block: (receiver: JsAny?, arguments: JsArray<JsAny?>) -> Unit): JsAny = voidFunctionObject(block)

fun JsAny.stringOrNull(): String? = readString(this)
fun JsAny.booleanOrNull(): Boolean? = readBoolean(this)?.let(::unboxBoolean)
fun JsAny.numberOrNull(): Double? = readNumber(this)?.let(::unboxNumber)
