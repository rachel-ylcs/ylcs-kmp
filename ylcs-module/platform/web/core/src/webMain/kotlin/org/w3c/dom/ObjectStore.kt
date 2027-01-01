package org.w3c.dom

@OptIn(ExperimentalWasmJsInterop::class)
external interface ObjectStore : JsAny {
    val name: String
    val keyPath: JsAny?
    val autoIncrement: Boolean
    fun get(key: JsAny): DatabaseRequest<JsAny?>
    fun getAll(query: JsAny? = definedExternally, count: Int = definedExternally): DatabaseRequest<JsArray<JsAny?>>
    fun add(value: JsAny?, key: JsAny = definedExternally): DatabaseRequest<JsAny>
    fun put(value: JsAny?, key: JsAny = definedExternally): DatabaseRequest<JsAny>
    fun delete(key: JsAny): DatabaseRequest<JsAny?>
    fun clear(): DatabaseRequest<JsAny?>
    fun count(query: JsAny? = definedExternally): DatabaseRequest<JsNumber>
}
