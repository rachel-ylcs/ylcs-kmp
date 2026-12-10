package love.yinlin.foundation.picker

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.Sink
import kotlinx.io.Source
import love.yinlin.coroutines.Coroutines
import love.yinlin.data.MimeType
import love.yinlin.extension.catchingNull
import love.yinlin.extension.cleaning
import love.yinlin.extension.throwClean
import love.yinlin.foundation.PlatformContextProvider
import love.yinlin.io.Sources
import love.yinlin.uri.HarmonyFileUri
import love.yinlin.uri.ImplicitUri
import love.yinlin.platform.harmony.arkts.HarmonyPhotoPickerMediaType
import love.yinlin.platform.harmony.arkts.saveDocuments
import love.yinlin.platform.harmony.arkts.selectDocuments
import love.yinlin.platform.harmony.arkts.selectPhotoUris
import love.yinlin.platform.harmony.napi.HarmonyNapi
import love.yinlin.platform.harmony.napi.HarmonyPromise
import love.yinlin.platform.harmony.napi.ArkValue
import kotlin.concurrent.Volatile

actual class Picker actual constructor(private val context: PlatformContextProvider) : AutoCloseable {
    private val mutex = Mutex()
    @Volatile
    private var closed = false
    private var pending: HarmonyPromise<List<String>?>? = null

    actual override fun close() {
        closed = true
        Coroutines.dispatchUI { pending?.cancel() }
    }

    private suspend fun select(limit: Int, start: HarmonyNapi.(ArkValue) -> HarmonyPromise<List<String>?>): List<HarmonyFileUri>? = mutex.withLock {
        Coroutines.main {
            check(!closed) { "Picker is closed" }
            val binding = context.abilityBinding ?: return@main null

            val request = context.withAbilityContext(binding, start)
            pending = request
            cleaning({
                val paths = request.await() ?: return@main null
                if (paths.isEmpty()) return@main null
                if (closed || context.abilityBinding != binding) return@main null
                check(paths.size <= limit) { "Too many selected files" }
                paths.map { HarmonyFileUri(context, binding, it) }
            }) {
                pending = null
            }
        }
    }

    private fun filters(mimeTypes: List<String>, patterns: List<String>): List<String> {
        val extensions = patterns.flatMap { it.split(';', ',') }.mapNotNull {
            it.trim().removePrefix("*.").removePrefix(".").takeIf { value ->
                value.isNotEmpty() && '*' !in value && '/' !in value
            }?.let { value -> ".$value" }
        }.distinct()

        if (extensions.isNotEmpty()) return extensions

        return mimeTypes.mapNotNull { type ->
            when (type) {
                MimeType.JPG -> ".jpg"
                MimeType.PNG -> ".png"
                MimeType.WEBP -> ".webp"
                MimeType.PDF -> ".pdf"
                MimeType.MP4 -> ".mp4"
                MimeType.TEXT -> ".txt"
                else -> null
            }
        }.distinct()
    }

    actual suspend fun pickPicture(): Source? = select(1) {
        selectPhotoUris(it, 1, HarmonyPhotoPickerMediaType.Image)
    }?.firstOrNull()?.source()

    actual suspend fun pickPicture(maxNum: Int): Sources<Source>? {
        require(maxNum > 0)
        val selected = select(maxNum) { selectPhotoUris(it, maxNum, HarmonyPhotoPickerMediaType.Image) } ?: return null
        val sources = mutableListOf<Source>()
        return throwClean({
            for (uri in selected) sources.add(uri.source())
            Sources(sources)
        }) {
            for (source in sources) {
                catchingNull { source.close() }
            }
        }
    }

    actual suspend fun pickFile(mimeType: List<String>, filter: List<String>): Source? = select(1) {
        selectDocuments(it, 1, filters(mimeType, filter))
    }?.firstOrNull()?.source()

    actual suspend fun pickPath(mimeType: List<String>, filter: List<String>): ImplicitUri? = select(1) {
        selectDocuments(it, 1, filters(mimeType, filter))
    }?.firstOrNull()

    actual suspend fun savePath(filename: String, mimeType: String, filter: String): ImplicitUri? = select(1) {
        val name = filename.replace('\\', '/').substringAfterLast('/')
        require(name.isNotBlank() && name != "." && name != "..")
        saveDocuments(it, [name], filters([mimeType], [filter]))
    }?.firstOrNull()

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
