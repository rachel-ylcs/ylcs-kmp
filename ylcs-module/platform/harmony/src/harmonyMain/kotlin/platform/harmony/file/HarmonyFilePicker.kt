@file:OptIn(ExperimentalForeignApi::class)

package platform.harmony.file

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.napi.HarmonyNapi
import platform.harmony.napi.HarmonyPromise
import platform.harmony.napi.napi_value
import platform.harmony.napi.promise

/** 在当前 UIAbility 的句柄作用域内启动文件选择。返回系统给出的原始 URI。 */
fun HarmonyNapi.selectDocuments(context: napi_value, limit: Int, extensions: List<String>): HarmonyPromise<List<String>?> {
    val picker = documentPicker(context)
    val options = objectValue()
    put(options, "maxSelectNumber", number(limit))
    if (extensions.isNotEmpty()) put(options, "fileSuffixFilters", strings(extensions))
    return promise(call(picker, "select", options)) { result ->
        result?.let { readStrings(it) }?.takeIf { it.isNotEmpty() }
    }
}

/** 在当前 UIAbility 的句柄作用域内启动图片选择。返回系统给出的原始 URI。 */
fun HarmonyNapi.selectPictures(context: napi_value, limit: Int): HarmonyPromise<List<String>?> {
    val module = module("@ohos.file.photoAccessHelper")
    val picker = construct(property(module, "PhotoViewPicker"), context)
    val options = objectValue()
    put(options, "maxSelectNumber", number(limit))
    put(options, "MIMEType", string("image/*"))
    return promise(call(picker, "select", options)) { result ->
        result?.let { readStrings(property(it, "photoUris")) }?.takeIf { it.isNotEmpty() }
    }
}

/** 在当前 UIAbility 的句柄作用域内启动保存对话框。返回系统给出的原始 URI。 */
fun HarmonyNapi.saveDocument(context: napi_value, filename: String, extensions: List<String>): HarmonyPromise<List<String>?> {
    val picker = documentPicker(context)
    val options = objectValue()
    put(options, "newFileNames", strings([filename]))
    if (extensions.isNotEmpty()) put(options, "fileSuffixChoices", strings(extensions))
    return promise(call(picker, "save", options)) { result ->
        result?.let { readStrings(it) }?.takeIf { it.isNotEmpty() }
    }
}

private fun HarmonyNapi.documentPicker(context: napi_value): napi_value = construct(property(module("@ohos.file.picker"), "DocumentViewPicker"), context)
