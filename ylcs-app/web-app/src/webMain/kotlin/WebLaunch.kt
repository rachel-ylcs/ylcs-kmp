@file:OptIn(ExperimentalWasmJsInterop::class)

import kotlinx.browser.window
import love.yinlin.compose.screen.DeepLink
import love.yinlin.uri.Scheme
import love.yinlin.uri.Uri
import love.yinlin.uri.WebFileUri
import love.yinlin.web.browser.onLaunch
import org.w3c.dom.url.URL
import org.w3c.files.File
import org.w3c.filesystem.FileSystemFileHandle
import kotlin.js.get

private val protocolScheme = Scheme("web+rachel")

private fun receiveSharedMod(onFile: (File) -> Unit): Unit = js("window.rachelReceiveSharedMod && window.rachelReceiveSharedMod(onFile)")

private fun forwardLink(targetUrl: String) {
    val url = URL(targetUrl)
    if (url.origin != window.location.origin) return
    val uri = url.searchParams.get("deeplink")?.let(Uri::parse) ?: return
    if (uri.scheme == protocolScheme || uri.scheme == Scheme.Rachel) {
        DeepLink.navigate(uri.copy(scheme = Scheme.Rachel))
    }
}

internal fun listenForWebLaunches() {
    val initialUrl = window.location.href
    forwardLink(initialUrl)
    var firstLaunch = true
    window.onLaunch { launch ->
        // 浏览器可能把加载当前文档的导航也加入 LaunchQueue。
        val target = launch.targetURL
        val alreadyForwarded = firstLaunch && target == initialUrl
        firstLaunch = false

        val files = launch.files
        val mod = (0 ..< files.length).firstNotNullOfOrNull { index ->
            files[index]?.takeIf { it.kind == "file" && it.name.endsWith(".rachel", ignoreCase = true) }
        }
        if (mod != null) DeepLink.navigate(WebFileUri.registerLaunch(mod.unsafeCast<FileSystemFileHandle>()))
        else if (!target.isNullOrEmpty() && !alreadyForwarded) forwardLink(target)
    }
    receiveSharedMod { file -> DeepLink.navigate(WebFileUri.registerLaunch(file)) }
}
