package love.yinlin.compose.ui.widget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import love.yinlin.foundation.LocalPlatformContext
import love.yinlin.compose.Theme
import love.yinlin.compose.state.rememberFalse
import love.yinlin.compose.state.rememberNull
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.input.PrimaryButton
import love.yinlin.compose.ui.input.SecondaryButton
import love.yinlin.compose.ui.text.Text
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.catchingError
import love.yinlin.exception.cleaning
import love.yinlin.lang.then
import love.yinlin.foundation.PlatformContextProvider
import love.yinlin.foundation.fs.File
import love.yinlin.foundation.fs.PlatformFileSystem
import love.yinlin.platform.harmony.arkts.fileUriFromPath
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
    var working by rememberFalse()
    var error: String? by rememberNull()

    val scan: (Boolean) -> Unit = scan@{ useImage ->
        if (working) return@scan
        working = true
        error = null

        scope.launch {
            cleaning({
                val failure = catchingError {
                    val binding = checkNotNull(provider.abilityBinding)
                    val value = if (useImage) {
                        val data = select() ?: return@catchingError

                        if (provider.abilityBinding != binding) return@catchingError

                        scanImage(provider, binding, data)
                    }
                    else scanCamera(provider, binding)

                    if (provider.abilityBinding != binding) return@catchingError

                    if (!value.isNullOrEmpty()) deliver(value)
                    else if (useImage) error = "未识别到二维码"
                }
                if (failure != null) error = "扫码失败"
            }) {
                working = false
            }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Theme.padding.g10, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Theme.padding.g10),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PrimaryButton(text = "扫码", enabled = !working, onClick = { scan(false) })
            SecondaryButton(text = "相册", icon = Icons.AddPhotoAlternate, enabled = !working, onClick = { scan(true) })
        }
        error?.then { Text(it) }
    }
}

private suspend fun scanCamera(provider: PlatformContextProvider, binding: Long): String = provider.awaitAbilityPromise(
    binding = binding,
    start = { context -> call(scanKit(), "scan", context) }
) { result -> readString(checkNotNull(result)) }

private suspend fun scanImage(provider: PlatformContextProvider, binding: Long, data: ByteArray): String? {
    require(data.isNotEmpty() && data.size <= 20 * 1024 * 1024)

    val cache = PlatformFileSystem.cachePath(provider.rawContext, "")
    cache.mkdir()

    val file = File(cache, "qrcode-${Uuid.generateV7()}.img")

    cleaning({
        check(file.writeByteArray(data))

        return provider.awaitAbilityPromise(binding, {
            call(scanKit(), "decode", string(fileUriFromPath(file.path)))
        }) { result -> readString(checkNotNull(result)).ifEmpty { null } }
    }) {
        Coroutines.wait { file.delete() }
    }
}
