@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.dom

import org.w3c.dom.events.EventTarget
import kotlin.js.*

external interface Permissions : JsAny {
    fun query(descriptor: JsAny): Promise<PermissionStatus>
}

external abstract class PermissionStatus : EventTarget {
    val state: String
}

external interface Scheduler : JsAny {
    fun postTask(action: () -> JsAny?, options: JsAny = definedExternally): Promise<JsAny?>
}

external abstract class Navigation : EventTarget {
    val currentEntry: NavigationEntry?
    val canGoBack: Boolean
    val canGoForward: Boolean
    fun navigate(url: String, options: JsAny = definedExternally): NavigationResult
    fun back(options: JsAny = definedExternally): NavigationResult
    fun forward(options: JsAny = definedExternally): NavigationResult
    fun traverseTo(key: String, options: JsAny = definedExternally): NavigationResult
    fun entries(): JsArray<NavigationEntry>
}

external abstract class NavigationEntry : EventTarget {
    val key: String
    val id: String
    val url: String?
    val index: Int
    val sameDocument: Boolean
    fun getState(): JsAny?
}

external interface NavigationResult : JsAny {
    val committed: Promise<NavigationEntry>
    val finished: Promise<NavigationEntry>
}

external abstract class CookieStore : EventTarget {
    fun get(name: String): Promise<Cookie?>
    fun getAll(options: JsAny = definedExternally): Promise<JsArray<Cookie>>
    fun set(name: String, value: String): Promise<JsAny?>
    fun delete(name: String): Promise<JsAny?>
}

external interface Cookie : JsAny {
    val name: String
    val value: String
}
