@file:OptIn(ExperimentalWasmJsInterop::class)

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.browser.window

private fun shouldSuggestPwaInstall(): Boolean = js("window.rachelPwaInstall && window.rachelPwaInstall.shouldSuggest() || false")
private fun canPromptPwaInstall(): Boolean = js("window.rachelPwaInstall && window.rachelPwaInstall.canInstall() || false")
private fun promptPwaInstall(): Unit = js("window.rachelPwaInstall.prompt()")

@Stable
internal object PWAInstallation {
    private var canInstall by mutableStateOf(canPromptPwaInstall())

    init {
        window.addEventListener("rachel-pwa-install-change") {
            canInstall = canPromptPwaInstall()
        }
    }

    val shouldSuggest: Boolean get() = shouldSuggestPwaInstall()
    val installAction: (() -> Unit)? get() = if (canInstall) ::promptPwaInstall else null
}
