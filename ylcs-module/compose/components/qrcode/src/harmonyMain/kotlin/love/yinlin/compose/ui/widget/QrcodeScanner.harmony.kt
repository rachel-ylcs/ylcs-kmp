@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.compose.ui.widget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import love.yinlin.compose.LocalPlatformContext
import love.yinlin.compose.Theme
import love.yinlin.compose.ui.input.PrimaryButton
import love.yinlin.compose.ui.input.SecondaryButton
import love.yinlin.compose.ui.text.Text
import love.yinlin.extension.catchingError
import love.yinlin.foundation.PlatformContextProvider
import love.yinlin.fs.File
import love.yinlin.fs.PlatformFileSystem
import kotlin.uuid.Uuid

@Composable
actual fun QrcodeScanner(
    modifier: Modifier,
    onData: suspend () -> ByteArray?,
    onResult: (String) -> Unit,
) {
    val provider = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val select by rememberUpdatedState(onData)
    val deliver by rememberUpdatedState(onResult)
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val scan: (Boolean) -> Unit = { useImage ->
        working = true
        error = null
        scope.launch {
            try {
                val failure = catchingError {
                    val binding = checkNotNull(provider.abilityBinding) { "扫码需要可用的 UIAbility 上下文" }
                    val value = if (useImage) {
                        val data = select() ?: return@catchingError
                        if (provider.abilityBinding != binding) return@catchingError
                        scanImage(provider, binding, data)
                    }
                    else scanCamera(provider, binding)
                    if (provider.abilityBinding != binding) return@catchingError
                    if (!value.isNullOrEmpty()) deliver(value)
                    else if (useImage && value.isNullOrEmpty()) error = "未识别到二维码"
                }
                if (failure != null) error = failure.message ?: "无法扫描二维码"
            }
            finally {
                working = false
            }
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(Theme.padding.g10, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        PrimaryButton(text = "扫描二维码", enabled = !working) { scan(false) }
        SecondaryButton(text = "从图片识别", enabled = !working) { scan(true) }
        error?.let { Text(it) }
    }
}

private suspend fun scanCamera(provider: PlatformContextProvider, binding: Long): String =
    provider.awaitAbilityPromise(binding, { context -> call(scanKit(), "scan", context) }) { result -> readString(checkNotNull(result)) }

private suspend fun scanImage(provider: PlatformContextProvider, binding: Long, data: ByteArray): String? {
    require(data.isNotEmpty() && data.size <= 20 * 1024 * 1024) { "请选择不超过 20 MB 的图片" }
    val cache = PlatformFileSystem.cachePath(provider.rawContext, "")
    cache.mkdir()
    val file = File(cache, "qrcode-${Uuid.generateV7()}.img")
    try {
        check(file.writeByteArray(data)) { "无法读取所选图片" }
        return provider.awaitAbilityPromise(binding, {
            val uri = call(module("@ohos.file.fileuri"), "getUriFromPath", string(file.path))
            call(scanKit(), "decode", uri)
        }) { result -> readString(checkNotNull(result)).ifEmpty { null } }
    }
    finally {
        withContext(NonCancellable) { file.delete() }
    }
}
