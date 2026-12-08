@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.picker

import kotlinx.cinterop.*
import kotlinx.coroutines.CancellableContinuation
import love.yinlin.concurrent.Lock
import love.yinlin.extension.cleaning
import love.yinlin.foundation.picker.interop.rachel_picker_error
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class NativePickerRequest(
    private val continuation: CancellableContinuation<List<String>?>,
    private val onFinished: (NativePickerRequest) -> Unit
) {
    private val lock = Lock()
    private var finished = false
    private val reference = StableRef.create(this)
    val userdata: COpaquePointer = reference.asCPointer()

    fun cancel() = continuation.cancel()

    fun complete(list: CPointer<CPointerVar<ByteVar>>?) {
        if (!lock.synchronized {
            if (finished) false
            else {
                finished = true
                true
            }
        }) return

        cleaning({
            val result = runCatching {
                checkNotNull(list) { rachel_picker_error()?.toKString() ?: "File dialog failed" }
                buildList {
                    var index = 0
                    while (true) {
                        val path = list[index++] ?: break
                        add(path.toKString())
                    }
                }.takeIf { it.isNotEmpty() }
            }

            if (continuation.isActive) {
                result.fold({ continuation.resume(it) }, { continuation.resumeWithException(it) })
            }
        }) {
            onFinished(this)
            reference.dispose()
        }
    }

    fun fail(error: Throwable) {
        if (!lock.synchronized {
            if (finished) false
            else {
                finished = true
                true
            }
        }) return

        cleaning({
            if (continuation.isActive) continuation.resumeWithException(error)
        }) {
            onFinished(this)
            reference.dispose()
        }
    }
}
