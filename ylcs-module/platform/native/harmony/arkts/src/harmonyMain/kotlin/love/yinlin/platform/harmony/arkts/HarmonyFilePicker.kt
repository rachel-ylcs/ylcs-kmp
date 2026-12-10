package love.yinlin.platform.harmony.arkts

import love.yinlin.platform.harmony.napi.*

private val PhotoPickerModule = ArkModuleSource.System("@ohos.file.photoAccessHelper")
private val DocumentPickerModule = ArkModuleSource.System("@ohos.file.picker")

enum class HarmonyPhotoPickerMediaType(internal val mimeType: String) {
    Image("image/*"),
    Video("video/*"),
    ImageOrVideo("*/*"),
}

private fun HarmonyNapi.documentPicker(context: ArkValue): ArkValue = construct(property(loadArkExports(DocumentPickerModule), "DocumentViewPicker"), context)

fun HarmonyNapi.selectDocuments(context: ArkValue, limit: Int, extensions: List<String>): HarmonyPromise<List<String>?> {
    val picker = documentPicker(context)
    val options = objectValue()
    put(options, "maxSelectNumber", number(limit))
    if (extensions.isNotEmpty()) put(options, "fileSuffixFilters", strings(extensions))
    return promise(call(picker, "select", options)) { result ->
        result?.let { readStrings(it) }
    }
}

fun HarmonyNapi.selectPhotoUris(context: ArkValue, limit: Int, mediaType: HarmonyPhotoPickerMediaType): HarmonyPromise<List<String>?> {
    val module = loadArkExports(PhotoPickerModule)
    val picker = construct(property(module, "PhotoViewPicker"), context)
    val options = objectValue()
    put(options, "maxSelectNumber", number(limit))
    put(options, "MIMEType", string(mediaType.mimeType))
    return promise(call(picker, "select", options)) { result ->
        result?.let { readStrings(property(it, "photoUris")) }
    }
}

fun HarmonyNapi.saveDocuments(context: ArkValue, filenames: List<String>, extensions: List<String>): HarmonyPromise<List<String>?> {
    val picker = documentPicker(context)
    val options = objectValue()
    put(options, "newFileNames", strings(filenames))
    if (extensions.isNotEmpty()) put(options, "fileSuffixChoices", strings(extensions))
    return promise(call(picker, "save", options)) { result ->
        result?.let { readStrings(it) }
    }
}
