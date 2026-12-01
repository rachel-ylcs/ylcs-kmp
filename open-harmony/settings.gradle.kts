import java.util.Properties

pluginManagement {
    includeBuild("../build-logic")
    repositories {
        mavenCentral()
        google()
        gradlePluginPortal()
    }
}

rootProject.name = "rachel-open-harmony"
apply(from = "gradle/toolchain.settings.gradle.kts")

val localProperties = Properties()
val localFile = settingsDir.parentFile.resolve("local.properties")
if (localFile.isFile) localFile.inputStream().use(localProperties::load)
val harmony = !localProperties.getProperty("rachel.harmony")?.trim().equals("false", ignoreCase = true)
val extras = gradle.extensions.extraProperties

val sdkPath = if (harmony) {
    localProperties.getProperty("harmony.sdk.dir")?.let { extras.set("harmony.sdk.dir", it) }
    apply(from = "gradle/environment-check.settings.gradle.kts")
    extras.get("rachel.harmony.nativeSdk") as String
} else null

gradle.rootProject {
    tasks.register("resolveHarmonySdk") {
        doLast {
            checkNotNull(sdkPath) { "根目录 local.properties 的 rachel.harmony=false 已禁用鸿蒙构建" }
            println("OHOS_NATIVE_SDK=$sdkPath")
        }
    }
}
