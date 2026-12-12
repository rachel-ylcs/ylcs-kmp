import androidx.compose.runtime.Composable
import love.yinlin.RachelApplication
import love.yinlin.compose.ui.floating.DialogConfirm
import love.yinlin.foundation.PlatformContext

fun main() = object : RachelApplication(PlatformContext.Instance) {
    private val pwaInstall = DialogConfirm()

    private val installText = """
渐进式网页应用(PWA) 将网页安装成设备上的APP
- 从桌面图标或开始菜单直接打开
- 脱离浏览器在独立窗口使用
- 支持更多银临茶舍网页版特有功能
关闭后仍可在浏览器菜单「安装应用」或「添加到主屏幕」找到
    """.trimIndent()

    init {
        sync(block = ::listenForWebLaunches)
        async(block = ::installPWA)
    }

    private suspend fun installPWA() {
        if (PWAInstallation.shouldSuggest) {
            val install = PWAInstallation.installAction
            if (install != null) {
                if (pwaInstall.open(title = "安装银临茶舍 PWA", content = installText)) install()
            }
        }
    }

    @Composable
    override fun OverlayContent() {
        pwaInstall.Land()
    }
}.run()
