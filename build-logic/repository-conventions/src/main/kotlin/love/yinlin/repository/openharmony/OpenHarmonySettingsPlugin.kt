package love.yinlin.repository.openharmony

import love.yinlin.gradle.BuildDefaults
import love.yinlin.repository.LocalProperties
import org.gradle.api.Plugin
import org.gradle.api.initialization.Settings
import java.io.File

fun Settings.applyHarmonySdkProfile(harmony: BuildDefaults.Harmony, directory: File) {
    apply(mapOf("from" to directory.resolve("gradle/sdk.settings.gradle.kts")))
    harmony.useHarmonySdkProfile(gradle.extensions.extraProperties.get("rachel.harmony.sdkProfile") as Map<*, *>)
}

internal fun BuildDefaults.Harmony.useHarmonySdkProfile(profile: Map<*, *>) {
    minSdk = profile["minSdk"] as Int
    compileSdk = profile["compileSdk"] as Int
    targetSdk = profile["targetSdk"] as Int?
}

class OpenHarmonySettingsPlugin : Plugin<Settings> {
    override fun apply(settings: Settings) {
        val repositoryDir = settings.layout.settingsDirectory.dir("..")
        val localProperties = LocalProperties.load(settings, repositoryDir.file("local.properties"))
        val enabled = localProperties.harmony
        val harmony = BuildDefaults.Harmony()
        settings.applyHarmonySdkProfile(harmony, settings.settingsDir)
        settings.extensions.add("harmony", harmony)
        settings.gradle.extensions.extraProperties.apply {
            set("rachel.harmony.enabled", enabled)
            set("rachel.harmony.sdkVersions", harmony)
            set("rachel.native.compose", localProperties.nativeCompose)
        }
        val sdk = if (enabled) settings.resolveOpenHarmonySdk(repositoryDir.asFile, localProperties["harmony.sdk.dir"], required = true) else null
        if (sdk != null) {
            val (python, version) = settings.requireOpenHarmonyPython(localProperties["harmony.python"])
            settings.gradle.extensions.extraProperties.set("rachel.harmony.python", python)
            println("[PASS] Python — $version — ${python.path}")
        }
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
