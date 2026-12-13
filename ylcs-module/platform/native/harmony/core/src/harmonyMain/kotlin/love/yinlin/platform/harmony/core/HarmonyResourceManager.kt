package love.yinlin.platform.harmony.core

/** Provides access to a HAP's resources. The owner serializes access and closes the manager when finished. */
interface HarmonyResourceManager : AutoCloseable {
    enum class ColorMode { Dark, Light, Unknown }

    class RawFileException(message: String? = null) : RuntimeException(message)

    fun hasRawFile(path: String): Boolean

    /** Reads a range, or the rest of the file when [size] is null. */
    fun readRawFile(path: String, offset: Long = 0, size: Long? = null): ByteArray

    /** Returns null if the system cannot read the resource configuration. */
    fun colorMode(): ColorMode?
}
