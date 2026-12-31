@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.dom

import org.w3c.dom.events.EventTarget
import kotlin.js.*

external interface IndexedDb : JsAny {
    fun open(name: String, version: Double = definedExternally): DatabaseOpenRequest
    fun deleteDatabase(name: String): DatabaseRequest<JsAny?>
    fun databases(): Promise<JsArray<DatabaseInfo>>
}

external interface DatabaseInfo : JsAny {
    val name: String
    val version: Double
}

external abstract class DatabaseRequest<T : JsAny?> : EventTarget {
    val result: T
    val error: JsAny?
    val readyState: String
    val transaction: DatabaseTransaction?
}

external abstract class DatabaseOpenRequest : DatabaseRequest<Database>

external abstract class Database : EventTarget {
    val name: String
    val version: Double
    fun createObjectStore(name: String, options: JsAny = definedExternally): ObjectStore
    fun deleteObjectStore(name: String)
    fun transaction(stores: JsAny, mode: String = definedExternally, options: JsAny = definedExternally): DatabaseTransaction
    fun transaction(store: String, mode: String = definedExternally, options: JsAny = definedExternally): DatabaseTransaction
    fun close()
}

external abstract class DatabaseTransaction : EventTarget {
    val db: Database
    val mode: String
    val error: JsAny?
    fun objectStore(name: String): ObjectStore
    fun abort()
    fun commit()
}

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
