@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.browser

import org.w3c.dom.IndexedDb
import org.w3c.workers.CacheStorage
import kotlin.js.*

val Browser.indexedDb: IndexedDb? get() = this["indexedDB"]?.unsafeCast<IndexedDb>()
val Browser.caches: CacheStorage? get() = this["caches"]?.unsafeCast<CacheStorage>()
