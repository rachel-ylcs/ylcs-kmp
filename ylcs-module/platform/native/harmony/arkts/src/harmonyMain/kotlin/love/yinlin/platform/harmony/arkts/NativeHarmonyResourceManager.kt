@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.arkts

import cnames.structs.RawDir
import cnames.structs.RawFile as NativeRawFileHandle
import cnames.structs.ArkUI_DrawableDescriptor
import kotlinx.cinterop.*
import love.yinlin.platform.harmony.core.HarmonyResourceManager
import love.yinlin.platform.harmony.core.HarmonyResourceManager.ColorMode
import love.yinlin.platform.harmony.core.HarmonyResourceManager.Configuration
import love.yinlin.platform.harmony.core.HarmonyResourceManager.DrawableDescriptor
import love.yinlin.platform.harmony.core.HarmonyResourceManager.FileDescriptor
import love.yinlin.platform.harmony.core.HarmonyResourceManager.RawFile
import love.yinlin.platform.harmony.core.HarmonyResourceManager.RawDirectory
import love.yinlin.platform.harmony.core.HarmonyResourceManager.RawFile64
import love.yinlin.platform.harmony.core.HarmonyResourceManager.SeekOrigin
import love.yinlin.platform.harmony.core.HarmonyResourceManager.StringArray
import love.yinlin.platform.harmony.interop.*
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi
import platform.harmony.posix.SEEK_CUR
import platform.harmony.posix.SEEK_END
import platform.harmony.posix.SEEK_SET
import platform.harmony.posix.free
import platform.harmony.resources.*

fun HarmonyResourceManager.Companion.initNativeResourceManager(napi: HarmonyNapi, resources: ArkValue): HarmonyResourceManager? = napi.withNativeValue(resources) { env, value ->
    OH_ResourceManager_InitNativeResourceManager(env.reinterpret(), value.reinterpret())?.let(::NativeHarmonyResourceManager)
}

private class NativeHarmonyResourceManager(private var handle: HarmonyResourceManagerHandle?) : HarmonyResourceManager {
    override fun openRawFile(path: String): RawFile? {
        require('\u0000' !in path) { "A rawfile path cannot contain NUL" }
        return OH_ResourceManager_OpenRawFile(requireHandle(), path)?.let { NativeRawFile(this, it) }
    }

    override fun getRawFileSize(file: RawFile): Long = OH_ResourceManager_GetRawFileSize(file.requireHandle())

    override fun getRawFileOffset(file: RawFile): Long = OH_ResourceManager_GetRawFileOffset(file.requireHandle())

    override fun getRawFileRemainingLength(file: RawFile): Long = OH_ResourceManager_GetRawFileRemainingLength(file.requireHandle())

    override fun seekRawFile(file: RawFile, offset: Long, origin: SeekOrigin): Int =
        OH_ResourceManager_SeekRawFile(file.requireHandle(), offset, origin.whence)

    override fun readRawFile(file: RawFile, destination: ByteArray, offset: Int, length: Int): Int {
        val raw = file.requireHandle()
        require(offset in 0 .. destination.size && length in 0 .. destination.size - offset)
        if (length == 0) return 0
        return destination.usePinned { OH_ResourceManager_ReadRawFile(raw, it.addressOf(offset), length.toULong()) }
    }

    override fun closeRawFile(file: RawFile) {
        val raw = requireRawFile(file)
        val pointer = raw.handle ?: return
        raw.handle = null
        OH_ResourceManager_CloseRawFile(pointer)
    }

    override fun getRawFileDescriptor(file: RawFile): FileDescriptor? = memScoped {
        val descriptor = alloc<RachelRawFileDescriptor>()
        if (rachel_harmony_get_raw_file_descriptor(file.requireHandle(), descriptor.ptr) == 0) null
        else NativeFileDescriptor(this@NativeHarmonyResourceManager, DescriptorKind.Legacy, descriptor.fd, descriptor.start, descriptor.length)
    }

    override fun getRawFileDescriptorData(file: RawFile): FileDescriptor? = memScoped {
        val descriptor = alloc<RawFileDescriptor>()
        if (!OH_ResourceManager_GetRawFileDescriptorData(file.requireHandle(), descriptor.ptr)) null
        else NativeFileDescriptor(this@NativeHarmonyResourceManager, DescriptorKind.Data, descriptor.fd, descriptor.start, descriptor.length)
    }

    override fun getRawFileDescriptor64(file: RawFile64): FileDescriptor? = memScoped {
        val descriptor = alloc<RawFileDescriptor64>()
        if (!OH_ResourceManager_GetRawFileDescriptor64(file.requireHandle(), descriptor.ptr)) null
        else NativeFileDescriptor(this@NativeHarmonyResourceManager, DescriptorKind.Wide, descriptor.fd, descriptor.start, descriptor.length)
    }

    override fun releaseRawFileDescriptor(descriptor: FileDescriptor): Boolean = releaseDescriptor(descriptor, DescriptorKind.Legacy) { value ->
        val native = alloc<RachelRawFileDescriptor>()
        native.fd = value.fd
        native.start = value.start
        native.length = value.length
        rachel_harmony_release_raw_file_descriptor(native.ptr) != 0
    }

    override fun releaseRawFileDescriptorData(descriptor: FileDescriptor): Boolean = releaseDescriptor(descriptor, DescriptorKind.Data) { value ->
        val native = alloc<RawFileDescriptor>()
        native.fd = value.fd
        native.start = value.start
        native.length = value.length
        OH_ResourceManager_ReleaseRawFileDescriptorData(native.ptr)
    }

    override fun releaseRawFileDescriptor64(descriptor: FileDescriptor): Boolean = releaseDescriptor(descriptor, DescriptorKind.Wide) { value ->
        val native = alloc<RawFileDescriptor64>()
        native.fd = value.fd
        native.start = value.start
        native.length = value.length
        OH_ResourceManager_ReleaseRawFileDescriptor64(native.ptr)
    }

    private fun releaseDescriptor(descriptor: FileDescriptor, kind: DescriptorKind, release: MemScope.(FileDescriptor) -> Boolean): Boolean {
        require(descriptor is NativeFileDescriptor && descriptor.owner === this) { "The descriptor belongs to another resource manager" }
        require(descriptor.kind == kind) { "Release the descriptor with the SDK operation paired with its acquisition" }
        if (descriptor.released) return false
        val released = memScoped { release(descriptor) }
        if (released) descriptor.released = true
        return released
    }

    override fun openRawFile64(path: String): RawFile64? {
        require('\u0000' !in path) { "A rawfile path cannot contain NUL" }
        return OH_ResourceManager_OpenRawFile64(requireHandle(), path)?.let { NativeRawFile64(this, it) }
    }

    override fun getRawFileSize64(file: RawFile64): Long = OH_ResourceManager_GetRawFileSize64(file.requireHandle())

    override fun getRawFileOffset64(file: RawFile64): Long = OH_ResourceManager_GetRawFileOffset64(file.requireHandle())

    override fun getRawFileRemainingLength64(file: RawFile64): Long = OH_ResourceManager_GetRawFileRemainingLength64(file.requireHandle())

    override fun seekRawFile64(file: RawFile64, offset: Long, origin: SeekOrigin): Int =
        OH_ResourceManager_SeekRawFile64(file.requireHandle(), offset, origin.whence)

    private val SeekOrigin.whence: Int get() = when (this) {
            SeekOrigin.Start -> SEEK_SET
            SeekOrigin.Current -> SEEK_CUR
            SeekOrigin.End -> SEEK_END
    }

    override fun readRawFile64(file: RawFile64, destination: ByteArray, offset: Int, length: Int): Long {
        val raw = file.requireHandle()
        require(offset in 0 .. destination.size && length in 0 .. destination.size - offset) { "Invalid rawfile destination range" }
        if (length == 0) return 0L
        return destination.usePinned { OH_ResourceManager_ReadRawFile64(raw, it.addressOf(offset), length.toLong()) }
    }

    override fun closeRawFile64(file: RawFile64) {
        val raw = requireRawFile(file)
        val pointer = raw.handle ?: return
        raw.handle = null
        OH_ResourceManager_CloseRawFile64(pointer)
    }

    override fun openRawDir(path: String): RawDirectory? {
        require('\u0000' !in path) { "A raw directory path cannot contain NUL" }
        return OH_ResourceManager_OpenRawDir(requireHandle(), path)?.let { NativeRawDirectory(this, it) }
    }

    override fun isRawDir(path: String): Boolean {
        require('\u0000' !in path) { "A raw directory path cannot contain NUL" }
        return OH_ResourceManager_IsRawDir(requireHandle(), path)
    }

    override fun getRawFileCount(directory: RawDirectory): Int =
        OH_ResourceManager_GetRawFileCount(checkNotNull(requireDirectory(directory).handle) { "The raw directory is closed" })

    override fun getRawFileName(directory: RawDirectory, index: Int): String? =
        OH_ResourceManager_GetRawFileName(checkNotNull(requireDirectory(directory).handle) { "The raw directory is closed" }, index)?.toKString()

    override fun closeRawDir(directory: RawDirectory) {
        val raw = requireDirectory(directory)
        val pointer = raw.handle ?: return
        raw.handle = null
        OH_ResourceManager_CloseRawDir(pointer)
    }

    override fun getString(id: UInt): String? = readString { OH_ResourceManager_GetString(requireHandle(), id, it) }

    override fun getStringByName(name: String): String? = readString { OH_ResourceManager_GetStringByName(requireHandle(), name, it) }

    override fun getMedia(id: UInt, density: UInt): ByteArray? =
        readMedia { value, length -> rachel_harmony_get_media(requireHandle(), id, value, length, density) }

    override fun getMediaData(id: UInt, density: UInt): ByteArray? =
        readMedia { value, length -> OH_ResourceManager_GetMediaData(requireHandle(), id, value, length, density) }

    override fun getMediaByName(name: String, density: UInt): ByteArray? =
        readMedia { value, length -> rachel_harmony_get_media_by_name(requireHandle(), name, value, length, density) }

    override fun getMediaDataByName(name: String, density: UInt): ByteArray? =
        readMedia { value, length -> OH_ResourceManager_GetMediaDataByName(requireHandle(), name, value, length, density) }

    override fun getMediaBase64(id: UInt, density: UInt): String? =
        readTextMedia { value, length -> rachel_harmony_get_media_base64(requireHandle(), id, value, length, density) }

    override fun getMediaBase64Data(id: UInt, density: UInt): String? =
        readTextMedia { value, length -> OH_ResourceManager_GetMediaBase64Data(requireHandle(), id, value, length, density) }

    override fun getMediaBase64ByName(name: String, density: UInt): String? =
        readTextMedia { value, length -> rachel_harmony_get_media_base64_by_name(requireHandle(), name, value, length, density) }

    override fun getMediaBase64DataByName(name: String, density: UInt): String? =
        readTextMedia { value, length -> OH_ResourceManager_GetMediaBase64DataByName(requireHandle(), name, value, length, density) }

    override fun getDrawableDescriptor(id: UInt, density: UInt, type: UInt): DrawableDescriptor? =
        readDrawable { value -> rachel_harmony_get_drawable_descriptor(requireHandle(), id, value, density, type) }

    override fun getDrawableDescriptorData(id: UInt, density: UInt, type: UInt): DrawableDescriptor? =
        readDrawable { value -> OH_ResourceManager_GetDrawableDescriptorData(requireHandle(), id, value, density, type) }

    override fun getDrawableDescriptorByName(name: String, density: UInt, type: UInt): DrawableDescriptor? =
        readDrawable { value -> rachel_harmony_get_drawable_descriptor_by_name(requireHandle(), name, value, density, type) }

    override fun getDrawableDescriptorDataByName(name: String, density: UInt, type: UInt): DrawableDescriptor? =
        readDrawable { value -> OH_ResourceManager_GetDrawableDescriptorDataByName(requireHandle(), name, value, density, type) }

    override fun getSymbol(id: UInt): UInt? = memScoped {
        val value = alloc<UIntVar>()
        if (OH_ResourceManager_GetSymbol(requireHandle(), id, value.ptr) == SUCCESS) value.value else null
    }

    override fun getSymbolByName(name: String): UInt? = memScoped {
        val value = alloc<UIntVar>()
        if (OH_ResourceManager_GetSymbolByName(requireHandle(), name, value.ptr) == SUCCESS) value.value else null
    }

    override fun getLocales(includeSystem: Boolean): StringArray? =
        readStringArray { value, length -> rachel_harmony_get_locales(requireHandle(), value, length, if (includeSystem) 1 else 0) }

    override fun getLocalesData(includeSystem: Boolean): StringArray? =
        readStringArray { value, length -> OH_ResourceManager_GetLocalesData(requireHandle(), value, length, includeSystem) }

    override fun getStringArray(id: UInt): StringArray? =
        readStringArray { value, length -> OH_ResourceManager_GetStringArray(requireHandle(), id, value, length) }

    override fun getStringArrayByName(name: String): StringArray? =
        readStringArray { value, length -> OH_ResourceManager_GetStringArrayByName(requireHandle(), name, value, length) }

    override fun releaseStringArray(array: StringArray): Int = memScoped {
        require(array is NativeStringArray && array.owner === this@NativeHarmonyResourceManager) { "The string array belongs to another resource manager" }
        val pointer = array.handle ?: return@memScoped SUCCESS.toInt()
        val slot = alloc<CPointerVar<CPointerVar<ByteVar>>> { value = pointer }
        val status = OH_ResourceManager_ReleaseStringArray(slot.ptr, array.size)
        if (status == SUCCESS) array.handle = null
        status.toInt()
    }

    override fun getPluralString(id: UInt, quantity: UInt): String? =
        readString { OH_ResourceManager_GetPluralString(requireHandle(), id, quantity, it) }

    override fun getPluralStringByName(name: String, quantity: UInt): String? =
        readString { OH_ResourceManager_GetPluralStringByName(requireHandle(), name, quantity, it) }

    override fun getIntPluralString(id: UInt, quantity: UInt, argument: Int): String? =
        readString { OH_ResourceManager_GetIntPluralString(requireHandle(), id, quantity, it, argument) }

    override fun getIntPluralStringByName(name: String, quantity: UInt, argument: Int): String? =
        readString { OH_ResourceManager_GetIntPluralStringByName(requireHandle(), name, quantity, it, argument) }

    override fun getDoublePluralString(id: UInt, quantity: Double, argument: Double): String? =
        readString { OH_ResourceManager_GetDoublePluralString(requireHandle(), id, quantity, it, argument) }

    override fun getDoublePluralStringByName(name: String, quantity: Double, argument: Double): String? =
        readString { OH_ResourceManager_GetDoublePluralStringByName(requireHandle(), name, quantity, it, argument) }

    override fun addResource(path: String): Int = OH_ResourceManager_AddResource(requireHandle(), path).toInt()

    override fun removeResource(path: String): Int = OH_ResourceManager_RemoveResource(requireHandle(), path).toInt()

    private fun readMedia(read: (CPointer<CPointerVar<UByteVar>>, CPointer<ULongVar>) -> ResourceManager_ErrorCode): ByteArray? = memScoped {
        val output = alloc<CPointerVar<UByteVar>>()
        val length = alloc<ULongVar>()
        if (read(output.ptr, length.ptr) != SUCCESS) return@memScoped null
        val data = output.value ?: return@memScoped null
        try { data.readBytes(requireArraySize(length.value)) }
        finally { free(data) }
    }

    private fun readTextMedia(read: (CPointer<CPointerVar<ByteVar>>, CPointer<ULongVar>) -> ResourceManager_ErrorCode): String? = memScoped {
        val output = alloc<CPointerVar<ByteVar>>()
        val length = alloc<ULongVar>()
        if (read(output.ptr, length.ptr) != SUCCESS) return@memScoped null
        val text = output.value ?: return@memScoped null
        try { text.readBytes(requireArraySize(length.value)).decodeToString().trimEnd('\u0000') }
        finally { free(text) }
    }

    private fun readDrawable(read: (CPointer<CPointerVar<ArkUI_DrawableDescriptor>>) -> ResourceManager_ErrorCode): DrawableDescriptor? = memScoped {
        val output = alloc<CPointerVar<ArkUI_DrawableDescriptor>>()
        if (read(output.ptr) != SUCCESS) null else output.value?.let(::NativeDrawableDescriptor)
    }

    private fun readStringArray(read: (CPointer<CPointerVar<CPointerVar<ByteVar>>>, CPointer<UIntVar>) -> ResourceManager_ErrorCode): StringArray? = memScoped {
        val output = alloc<CPointerVar<CPointerVar<ByteVar>>>()
        val length = alloc<UIntVar>()
        if (read(output.ptr, length.ptr) != SUCCESS) return@memScoped null
        output.value?.let { NativeStringArray(this@NativeHarmonyResourceManager, it, length.value) }
    }

    override fun getColor(id: UInt): UInt? = memScoped {
        val value = alloc<UIntVar>()
        if (OH_ResourceManager_GetColor(requireHandle(), id, value.ptr) == SUCCESS) value.value else null
    }

    override fun getColorByName(name: String): UInt? = memScoped {
        val value = alloc<UIntVar>()
        if (OH_ResourceManager_GetColorByName(requireHandle(), name, value.ptr) == SUCCESS) value.value else null
    }

    override fun getInt(id: UInt): Int? = memScoped {
        val value = alloc<IntVar>()
        if (OH_ResourceManager_GetInt(requireHandle(), id, value.ptr) == SUCCESS) value.value else null
    }

    override fun getIntByName(name: String): Int? = memScoped {
        val value = alloc<IntVar>()
        if (OH_ResourceManager_GetIntByName(requireHandle(), name, value.ptr) == SUCCESS) value.value else null
    }

    override fun getFloat(id: UInt): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_ResourceManager_GetFloat(requireHandle(), id, value.ptr) == SUCCESS) value.value else null
    }

    override fun getFloatByName(name: String): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_ResourceManager_GetFloatByName(requireHandle(), name, value.ptr) == SUCCESS) value.value else null
    }

    override fun getBool(id: UInt): Boolean? = memScoped {
        val value = alloc<BooleanVar>()
        if (OH_ResourceManager_GetBool(requireHandle(), id, value.ptr) == SUCCESS) value.value else null
    }

    override fun getBoolByName(name: String): Boolean? = memScoped {
        val value = alloc<BooleanVar>()
        if (OH_ResourceManager_GetBoolByName(requireHandle(), name, value.ptr) == SUCCESS) value.value else null
    }

    private fun readString(read: (CPointer<CPointerVar<ByteVar>>) -> ResourceManager_ErrorCode): String? = memScoped {
        val output = alloc<CPointerVar<ByteVar>>()
        if (read(output.ptr) != SUCCESS) return@memScoped null
        val text = output.value ?: return@memScoped null
        try { text.toKString() }
        finally { free(text) }
    }

    override fun getConfiguration(): Configuration? =
        readConfiguration(::OH_ResourceManager_GetConfiguration)

    override fun getResourceConfiguration(): Configuration? =
        readConfiguration(::OH_ResourceManager_GetResourceConfiguration)

    private fun readConfiguration(read: (HarmonyResourceManagerHandle, CPointer<ResourceManager_Configuration>) -> ResourceManager_ErrorCode): Configuration? {
        val manager = requireHandle()
        val configuration = nativeHeap.alloc<ResourceManager_Configuration>().ptr
        if (read(manager, configuration) != SUCCESS) {
            nativeHeap.free(configuration)
            return null
        }
        return NativeConfiguration(this, configuration)
    }

    override fun releaseConfiguration(configuration: Configuration): Int {
        require(configuration is NativeConfiguration && configuration.owner === this) { "The configuration belongs to another resource manager" }
        val pointer = configuration.handle ?: return SUCCESS.toInt()
        configuration.handle = null
        return try { OH_ResourceManager_ReleaseConfiguration(pointer).toInt() }
        finally { nativeHeap.free(pointer) }
    }

    override fun releaseNativeResourceManager() {
        val manager = handle ?: return
        handle = null
        OH_ResourceManager_ReleaseNativeResourceManager(manager)
    }

    private fun requireHandle(): HarmonyResourceManagerHandle = checkNotNull(handle) { "The Harmony resource manager is closed" }

    private fun requireRawFile(file: RawFile64): NativeRawFile64 {
        require(file is NativeRawFile64 && file.owner === this) { "The rawfile belongs to another resource manager" }
        return file
    }

    private fun RawFile64.requireHandle(): HarmonyRawFileHandle = checkNotNull(requireRawFile(this).handle) { "The rawfile is closed" }

    private fun requireRawFile(file: RawFile): NativeRawFile {
        require(file is NativeRawFile && file.owner === this) { "The rawfile belongs to another resource manager" }
        return file
    }

    private fun RawFile.requireHandle(): CPointer<NativeRawFileHandle> = checkNotNull(requireRawFile(this).handle) { "The rawfile is closed" }

    private class NativeRawFile(val owner: NativeHarmonyResourceManager, var handle: CPointer<NativeRawFileHandle>?) : RawFile

    private enum class DescriptorKind { Legacy, Data, Wide }

    private class NativeFileDescriptor(
        val owner: NativeHarmonyResourceManager,
        val kind: DescriptorKind,
        override val fd: Int,
        override val start: Long,
        override val length: Long,
    ) : FileDescriptor {
        var released = false
    }

    private class NativeDrawableDescriptor(private var handle: CPointer<ArkUI_DrawableDescriptor>?) : DrawableDescriptor {
        override fun <T> withNativeAddress(block: (Long) -> T): T {
            val descriptor = checkNotNull(handle) { "The drawable descriptor is released" }
            return block(descriptor.rawValue.toLong())
        }

        override fun close() {
            val descriptor = handle ?: return
            handle = null
            rachel_harmony_dispose_drawable_descriptor(descriptor)
        }
    }

    private class NativeStringArray(
        val owner: NativeHarmonyResourceManager,
        var handle: CPointer<CPointerVar<ByteVar>>?,
        val size: UInt,
    ) : StringArray {
        override val values: List<String> get() {
            val pointer = checkNotNull(handle) { "The string array is released" }
            return List(requireArraySize(size.toULong())) { index -> checkNotNull(pointer[index]).toKString() }
        }
    }

    private fun requireDirectory(directory: RawDirectory): NativeRawDirectory {
        require(directory is NativeRawDirectory && directory.owner === this) { "The raw directory belongs to another resource manager" }
        return directory
    }

    private class NativeRawFile64(val owner: NativeHarmonyResourceManager, var handle: HarmonyRawFileHandle?) : RawFile64

    private class NativeRawDirectory(val owner: NativeHarmonyResourceManager, var handle: CPointer<RawDir>?) : RawDirectory

    private class NativeConfiguration(
        val owner: NativeHarmonyResourceManager,
        var handle: CPointer<ResourceManager_Configuration>?,
    ) : Configuration {
        private val configuration get() = checkNotNull(handle) { "The resource configuration is released" }.pointed

        override val direction: Int get() = configuration.direction.toInt()
        override val locale: String? get() = configuration.locale?.toKString()
        override val deviceType: Int get() = configuration.deviceType.toInt()
        override val screenDensity: Int get() = configuration.screenDensity.toInt()
        override val mcc: UInt get() = configuration.mcc
        override val mnc: UInt get() = configuration.mnc
        override val colorMode: ColorMode get() = when (configuration.colorMode) {
            COLOR_MODE_DARK -> ColorMode.Dark
            COLOR_MODE_LIGHT -> ColorMode.Light
            else -> ColorMode.Unknown
        }
    }
}

private fun requireArraySize(length: ULong): Int {
    check(length <= Int.MAX_VALUE.toULong()) { "The resource exceeds the Kotlin array size limit" }
    return length.toInt()
}
