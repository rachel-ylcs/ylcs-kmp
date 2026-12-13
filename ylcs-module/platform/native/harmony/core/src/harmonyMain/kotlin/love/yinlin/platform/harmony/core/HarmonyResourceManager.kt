package love.yinlin.platform.harmony.core

/** The owner serializes access and releases the manager and its child resources. */
interface HarmonyResourceManager {
    enum class ColorMode { Dark, Light, Unknown }

    enum class SeekOrigin { Start, Current, End }

    interface RawFile64

    interface Configuration {
        val direction: Int
        val locale: String?
        val deviceType: Int
        val screenDensity: Int
        val colorMode: ColorMode
        val mcc: UInt
        val mnc: UInt
    }

    fun openRawFile64(path: String): RawFile64?
    fun getRawFileSize64(file: RawFile64): Long
    fun seekRawFile64(file: RawFile64, offset: Long, origin: SeekOrigin): Int
    fun readRawFile64(file: RawFile64, destination: ByteArray, offset: Int = 0, length: Int = destination.size - offset): Long
    fun closeRawFile64(file: RawFile64)
    fun getResourceConfiguration(): Configuration?
    fun releaseConfiguration(configuration: Configuration): Int
    fun releaseNativeResourceManager()

    companion object
}
