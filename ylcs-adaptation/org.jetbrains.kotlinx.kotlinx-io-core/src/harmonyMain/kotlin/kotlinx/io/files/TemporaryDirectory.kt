package kotlinx.io.files

import kotlinx.cinterop.*
import kotlinx.io.IOException
import platform.harmony.ability.ABILITY_RUNTIME_ERROR_CODE_CONTEXT_NOT_EXIST
import platform.harmony.ability.ABILITY_RUNTIME_ERROR_CODE_NO_ERROR
import platform.harmony.ability.OH_AbilityRuntime_ApplicationContextGetTempDir
import platform.harmony.posix.getenv

@OptIn(ExperimentalForeignApi::class)
public actual val SystemTemporaryDirectory: Path get() {
    val configuredDirectory = getenv("TMPDIR")?.toKString()?.takeIf { it.isNotBlank() } ?: getenv("TMP")?.toKString()?.takeIf { it.isNotBlank() }
    if (configuredDirectory != null) return Path(configuredDirectory)
    return memScoped {
        val capacity = 4096
        val buffer = allocArray<ByteVar>(capacity)
        val length = alloc<IntVar>()
        val result = OH_AbilityRuntime_ApplicationContextGetTempDir(buffer, capacity, length.ptr)
        if (result == ABILITY_RUNTIME_ERROR_CODE_CONTEXT_NOT_EXIST) return@memScoped Path("/tmp")
        if (result != ABILITY_RUNTIME_ERROR_CODE_NO_ERROR) throw IOException("Unable to obtain the application temporary directory: $result")
        Path(buffer.toKString())
    }
}
