@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.foundation.picker

import kotlinx.cinterop.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.IOException
import kotlinx.io.Sink
import kotlinx.io.Source
import love.yinlin.coroutines.Coroutines
import love.yinlin.extension.catchingError
import love.yinlin.extension.catchingNull
import love.yinlin.foundation.HarmonyNapi
import love.yinlin.foundation.PlatformContextProvider
import love.yinlin.io.Sources
import love.yinlin.uri.HarmonyFileUri
import love.yinlin.uri.ImplicitUri
import platform.harmony.napi.*
import kotlin.concurrent.Volatile

actual class Picker actual constructor(private val context: PlatformContextProvider) : AutoCloseable {
    private companion object Requests {
        // Node-API callbacks and registration both run on the ArkTS main thread.
        private var nextRequest = 0L
        private val requests = mutableMapOf<Long, CompletableDeferred<List<String>?>>()
        private val fulfilled = staticCFunction { env: napi_env?, info: napi_callback_info? -> Requests.finish(env, info, true, false) }
        private val photoFulfilled = staticCFunction { env: napi_env?, info: napi_callback_info? -> Requests.finish(env, info, true, true) }
        private val rejected = staticCFunction { env: napi_env?, info: napi_callback_info? -> Requests.finish(env, info, false, false) }

        private fun finish(env: napi_env?, info: napi_callback_info?, success: Boolean, pictures: Boolean): napi_value? = memScoped {
            if (env == null) return@memScoped null
            val count = alloc<ULongVar> { value = 1UL }
            val argument = alloc<napi_valueVar>()
            val data = alloc<COpaquePointerVar>()
            if (napi_get_cb_info(env, info, count.ptr, argument.ptr, null, data.ptr) != napi_ok) return@memScoped null
            val request = data.value?.rawValue?.toLong()?.let(requests::remove) ?: return@memScoped null
            if (success) {
                catchingError {
                    if (count.value == 0UL) request.complete(null)
                    else {
                        val js = HarmonyNapi(env)
                        val result = checkNotNull(argument.value)
                        val array = if (pictures) js.property(result, "photoUris") else result
                        request.complete(js.readStrings(array).takeIf { it.isNotEmpty() })
                    }
                }?.let { request.completeExceptionally(it) }
            }
            else request.completeExceptionally(IOException("OpenHarmony Picker request failed"))
            null
        }
    }

    private val mutex = Mutex()
    @Volatile private var closed = false
    private var pending: Long? = null

    actual override fun close() {
        closed = true
        Coroutines.dispatchUI { pending?.let { requests.remove(it)?.cancel() } }
    }

    private suspend fun select(limit: Int, extensions: List<String> = [], filename: String? = null, pictures: Boolean = false): List<HarmonyFileUri>? = mutex.withLock {
        Coroutines.main {
            check(!closed) { "Picker is closed" }
            val ability = context.ability ?: return@main null
            val id = ++nextRequest
            val request = CompletableDeferred<List<String>?>()
            requests[id] = request
            pending = id
            try {
                ability.withContext { env, abilityContext ->
                    val js = HarmonyNapi(env)
                    val module = js.module(if (pictures) "@ohos.file.photoAccessHelper" else "@ohos.file.picker")
                    val picker = js.construct(js.property(module, if (pictures) "PhotoViewPicker" else "DocumentViewPicker"), abilityContext)
                    val options = js.objectValue()
                    if (filename != null) {
                        val name = filename.replace('\\', '/').substringAfterLast('/')
                        require(name.isNotBlank() && name != "." && name != "..")
                        js.put(options, "newFileNames", js.strings([name]))
                        if (extensions.isNotEmpty()) js.put(options, "fileSuffixChoices", js.strings(extensions))
                    }
                    else if (pictures) {
                        js.put(options, "maxSelectNumber", js.number(limit))
                        js.put(options, "MIMEType", js.string("image/*"))
                    }
                    else {
                        js.put(options, "maxSelectNumber", js.number(limit))
                        if (extensions.isNotEmpty()) js.put(options, "fileSuffixFilters", js.strings(extensions))
                    }
                    val promise = js.call(picker, if (filename == null) "select" else "save", options)
                    val data = id.toCPointer<ByteVar>()
                    val onSuccess = js.value {
                        napi_create_function(env, "onPickerSuccess", 15UL, if (pictures) photoFulfilled else fulfilled, data, it)
                    }
                    val onFailure = js.value { napi_create_function(env, "onPickerFailure", 15UL, rejected, data, it) }
                    js.call(promise, "then", onSuccess, onFailure)
                }
                val paths = request.await() ?: return@main null
                if (context.ability !== ability) return@main null
                check(paths.size <= limit) { "Too many selected files" }
                paths.map { HarmonyFileUri(ability, it) }
            }
            finally {
                requests.remove(id)
                pending = null
            }
        }
    }

    private fun filters(mimeTypes: List<String>, patterns: List<String>): List<String> {
        val extensions = patterns.flatMap { it.split(';', ',') }.mapNotNull {
            it.trim().removePrefix("*.").removePrefix(".").takeIf { value -> value.isNotEmpty() && '*' !in value && '/' !in value }?.let { value -> ".$value" }
        }.distinct()
        if (extensions.isNotEmpty()) return extensions
        return mimeTypes.mapNotNull { type ->
            when (type) {
                "image/jpeg" -> ".jpg"
                "image/png" -> ".png"
                "image/webp" -> ".webp"
                "application/pdf" -> ".pdf"
                "video/mp4" -> ".mp4"
                "text/plain" -> ".txt"
                else -> null
            }
        }.distinct()
    }

    actual suspend fun pickPicture(): Source? = select(1, pictures = true)?.firstOrNull()?.source()

    actual suspend fun pickPicture(maxNum: Int): Sources<Source>? {
        require(maxNum > 0)
        val selected = select(maxNum, pictures = true) ?: return null
        val sources = mutableListOf<Source>()
        try {
            for (uri in selected) sources.add(uri.source())
            return Sources(sources)
        }
        catch (failure: Throwable) {
            for (source in sources) catchingNull { source.close() }
            throw failure
        }
    }

    actual suspend fun pickFile(mimeType: List<String>, filter: List<String>): Source? =
        select(1, filters(mimeType, filter))?.firstOrNull()?.source()

    actual suspend fun pickPath(mimeType: List<String>, filter: List<String>): ImplicitUri? =
        select(1, filters(mimeType, filter))?.firstOrNull()

    actual suspend fun savePath(filename: String, mimeType: String, filter: String): ImplicitUri? =
        select(1, filters([mimeType], [filter]), filename)?.firstOrNull()

    private suspend fun prepareSave(filename: String, mimeType: String): Pair<Any, Sink>? {
        val target = savePath(filename, mimeType, "*.*") as? HarmonyFileUri ?: return null
        return target to target.sink()
    }

    actual suspend fun prepareSavePicture(filename: String): Pair<Any, Sink>? = prepareSave(filename, "image/webp")
    actual suspend fun prepareSaveVideo(filename: String): Pair<Any, Sink>? = prepareSave(filename, "video/mp4")
    actual suspend fun actualSave(filename: String, origin: Any, sink: Sink) = sink.flush()

    actual suspend fun cleanSave(origin: Any, result: Boolean) {
        if (!result) (origin as HarmonyFileUri).delete()
    }
}
