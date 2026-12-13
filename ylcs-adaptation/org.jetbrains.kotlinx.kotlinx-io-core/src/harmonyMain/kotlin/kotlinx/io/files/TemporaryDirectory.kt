package kotlinx.io.files

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.io.IOException
import love.yinlin.platform.harmony.core.HarmonyDirectories
import platform.harmony.posix.getenv

@OptIn(ExperimentalForeignApi::class)
public actual val SystemTemporaryDirectory: Path get() {
    val configuredDirectory = getenv("TMPDIR")?.toKString()?.takeIf { it.isNotBlank() } ?: getenv("TMP")?.toKString()?.takeIf { it.isNotBlank() }
    if (configuredDirectory != null) return Path(configuredDirectory)
    val directory = try { HarmonyDirectories.temporary() }
    catch (failure: RuntimeException) { throw IOException(failure.message ?: "Unable to obtain the application temporary directory") }
    return Path(directory ?: "/tmp")
}
