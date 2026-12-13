package love.yinlin.platform.harmony.core

/** The owner serializes access and releases the manager and its child resources. */
interface HarmonyResourceManager {
    enum class ColorMode { Dark, Light, Unknown }

    enum class SeekOrigin { Start, Current, End }

    interface RawFile64

    interface RawFile

    interface FileDescriptor {
        val fd: Int
        val start: Long
        val length: Long
    }

    interface DrawableDescriptor : AutoCloseable {
        /** The address is borrowed and remains valid until [close]. */
        fun <T> withNativeAddress(block: (Long) -> T): T
    }

    interface StringArray {
        val values: List<String>
    }

    interface RawDirectory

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
    fun openRawFile(path: String): RawFile?
    fun getRawFileSize(file: RawFile): Long
    fun getRawFileOffset(file: RawFile): Long
    fun getRawFileRemainingLength(file: RawFile): Long
    fun seekRawFile(file: RawFile, offset: Long, origin: SeekOrigin): Int
    fun readRawFile(file: RawFile, destination: ByteArray, offset: Int = 0, length: Int = destination.size - offset): Int
    fun closeRawFile(file: RawFile)
    fun getRawFileDescriptor(file: RawFile): FileDescriptor?
    fun getRawFileDescriptorData(file: RawFile): FileDescriptor?
    fun releaseRawFileDescriptor(descriptor: FileDescriptor): Boolean
    fun releaseRawFileDescriptorData(descriptor: FileDescriptor): Boolean
    fun getRawFileDescriptor64(file: RawFile64): FileDescriptor?
    fun releaseRawFileDescriptor64(descriptor: FileDescriptor): Boolean
    fun getRawFileSize64(file: RawFile64): Long
    fun getRawFileOffset64(file: RawFile64): Long
    fun getRawFileRemainingLength64(file: RawFile64): Long
    fun seekRawFile64(file: RawFile64, offset: Long, origin: SeekOrigin): Int
    fun readRawFile64(file: RawFile64, destination: ByteArray, offset: Int = 0, length: Int = destination.size - offset): Long
    fun closeRawFile64(file: RawFile64)
    fun openRawDir(path: String): RawDirectory?
    fun isRawDir(path: String): Boolean
    fun getRawFileCount(directory: RawDirectory): Int
    fun getRawFileName(directory: RawDirectory, index: Int): String?
    fun closeRawDir(directory: RawDirectory)
    fun getString(id: UInt): String?
    fun getStringByName(name: String): String?
    fun getColor(id: UInt): UInt?
    fun getColorByName(name: String): UInt?
    fun getInt(id: UInt): Int?
    fun getIntByName(name: String): Int?
    fun getFloat(id: UInt): Float?
    fun getFloatByName(name: String): Float?
    fun getBool(id: UInt): Boolean?
    fun getBoolByName(name: String): Boolean?
    fun getMedia(id: UInt, density: UInt = 0U): ByteArray?
    fun getMediaData(id: UInt, density: UInt = 0U): ByteArray?
    fun getMediaByName(name: String, density: UInt = 0U): ByteArray?
    fun getMediaDataByName(name: String, density: UInt = 0U): ByteArray?
    fun getMediaBase64(id: UInt, density: UInt = 0U): String?
    fun getMediaBase64Data(id: UInt, density: UInt = 0U): String?
    fun getMediaBase64ByName(name: String, density: UInt = 0U): String?
    fun getMediaBase64DataByName(name: String, density: UInt = 0U): String?
    fun getDrawableDescriptor(id: UInt, density: UInt = 0U, type: UInt = 0U): DrawableDescriptor?
    fun getDrawableDescriptorData(id: UInt, density: UInt = 0U, type: UInt = 0U): DrawableDescriptor?
    fun getDrawableDescriptorByName(name: String, density: UInt = 0U, type: UInt = 0U): DrawableDescriptor?
    fun getDrawableDescriptorDataByName(name: String, density: UInt = 0U, type: UInt = 0U): DrawableDescriptor?
    fun getSymbol(id: UInt): UInt?
    fun getSymbolByName(name: String): UInt?
    fun getLocales(includeSystem: Boolean = false): StringArray?
    fun getLocalesData(includeSystem: Boolean): StringArray?
    fun getStringArray(id: UInt): StringArray?
    fun getStringArrayByName(name: String): StringArray?
    fun releaseStringArray(array: StringArray): Int
    fun getPluralString(id: UInt, quantity: UInt): String?
    fun getPluralStringByName(name: String, quantity: UInt): String?
    /** For resource formats that take one integer formatting argument. */
    fun getIntPluralString(id: UInt, quantity: UInt, argument: Int): String?
    /** For resource formats that take one integer formatting argument. */
    fun getIntPluralStringByName(name: String, quantity: UInt, argument: Int): String?
    /** For resource formats that take one double formatting argument. */
    fun getDoublePluralString(id: UInt, quantity: Double, argument: Double): String?
    /** For resource formats that take one double formatting argument. */
    fun getDoublePluralStringByName(name: String, quantity: Double, argument: Double): String?
    fun addResource(path: String): Int
    fun removeResource(path: String): Int
    fun getConfiguration(): Configuration?
    fun getResourceConfiguration(): Configuration?
    fun releaseConfiguration(configuration: Configuration): Int
    fun releaseNativeResourceManager()

    companion object
}
