package love.yinlin.repository.openharmony

import love.yinlin.repository.LocalProperties
import org.gradle.api.Plugin
import org.gradle.api.initialization.Settings

class OpenHarmonySettingsPlugin : Plugin<Settings> {
    override fun apply(settings: Settings) {
        val repositoryDir = settings.layout.settingsDirectory.dir("..")
        val localProperties = LocalProperties.load(settings, repositoryDir.file("local.properties"))
        val enabled = !localProperties["rachel.harmony"]?.trim().equals("false", ignoreCase = true)
        val sdk = if (enabled) settings.resolveOpenHarmonySdk(repositoryDir.asFile, localProperties["harmony.sdk.dir"], required = true) else null
        settings.gradle.rootProject {
            tasks.register("resolveHarmonySdk") {
                doLast {
                    checkNotNull(sdk) { "根目录 local.properties 的 rachel.harmony=false 已禁用鸿蒙构建" }
                    println("OHOS_NATIVE_SDK=${sdk.path}")
                }
            }
        }
    }
}
