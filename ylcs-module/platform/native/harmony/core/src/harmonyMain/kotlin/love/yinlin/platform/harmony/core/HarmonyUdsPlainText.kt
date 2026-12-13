@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import cnames.structs.OH_UdsPlainText
import kotlinx.cinterop.*
import platform.harmony.pasteboard.*

class HarmonyUdsPlainText private constructor(private var handle: CPointer<OH_UdsPlainText>?) : AutoCloseable {
    fun getContent(): String? = OH_UdsPlainText_GetContent(requireHandle())?.toKString()

    fun setContent(content: String): Int {
        require('\u0000' !in content)
        return OH_UdsPlainText_SetContent(requireHandle(), content)
    }

    fun destroy() {
        val current = handle ?: return
        handle = null
        OH_UdsPlainText_Destroy(current)
    }

    override fun close() = destroy()

    internal fun requireHandle(): CPointer<OH_UdsPlainText> = checkNotNull(handle) { "The UDS plain text is destroyed" }

    companion object {
        fun create(): HarmonyUdsPlainText? = OH_UdsPlainText_Create()?.let(::HarmonyUdsPlainText)
    }
}
