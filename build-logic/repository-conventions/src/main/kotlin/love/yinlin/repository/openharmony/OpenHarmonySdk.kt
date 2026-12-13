package love.yinlin.repository.openharmony

import groovy.json.JsonSlurper
import org.gradle.api.GradleException
import org.gradle.api.initialization.Settings
import java.io.File
import java.util.Properties

internal fun requireHarmonyCompileSdk(manifest: File, api: Int): Map<*, *> {
    val contents = JsonSlurper().parse(manifest) as Map<*, *>
    val installed = contents["apiVersion"]?.toString()?.toIntOrNull()
    check(installed == api) { "harmony.compileSdk requires OpenHarmony API $api. The SDK at ${manifest.parentFile} declares ${contents["apiVersion"]}." }
    return contents
}

internal fun Settings.resolveOpenHarmonySdk(repositoryDir: File, configuredSdkDir: String?, required: Boolean, report: (String) -> Unit = ::println): File? {
    val extras = gradle.extensions.extraProperties

    val os = System.getProperty("os.name")
    val arch = System.getProperty("os.arch").lowercase()
    val windows = os.startsWith("Windows", ignoreCase = true)
    val linux = os.startsWith("Linux", ignoreCase = true)
    if ((!windows && !linux) || arch !in setOf("amd64", "x86_64")) {
        throw GradleException("[ERROR] OpenHarmony — 当前 ohos_arm64 工具链支持 Windows x64 和 Linux x64 宿主，检测到 $os / $arch")
    }
    val exe = if (windows) ".exe" else ""
    val sdkPackage = Properties().apply {
        repositoryDir.resolve("open-harmony/upstream/sdk.properties").inputStream().use(::load)
    }
    val sdkKey = sdkPackage.getProperty("sha256").take(12)
    val managed = repositoryDir.resolve("vendor/open-harmony/sdk/$sdkKey/${if (windows) "windows" else "linux"}/native").canonicalFile
    extras.set("rachel.harmony.managedSdk", managed.path)
    val vendorDevEco = repositoryDir.resolve("vendor/open-harmony/deveco-sdk")
    val compileApi = (extras.properties["rachel.harmony.sdkProfile"] as? Map<*, *>)?.get("compileSdk") as? Int

    val configuredRoots = listOfNotNull(
        providers.gradleProperty("harmony.sdk.dir").orNull,
        configuredSdkDir,
        providers.environmentVariable("OHOS_NATIVE_SDK").orNull,
        providers.environmentVariable("DEVECO_SDK_HOME").orNull
    ).filter(String::isNotBlank)
    val installedDevEco = providers.environmentVariable("ProgramFiles").orNull?.let { "$it/Huawei/DevEco Studio/sdk" }
    val vendorDevEcoRoots = vendorDevEco.listFiles().orEmpty().filter(File::isDirectory).sortedByDescending { it.name }.map { it.path }
    val sdkRoots = configuredRoots + listOfNotNull(installedDevEco) + vendorDevEcoRoots + managed.path
    val nativeFiles = listOf(
        "llvm/bin/clang$exe",
        "llvm/bin/clang++$exe",
        "llvm/bin/llvm-readobj$exe",
        "llvm/include/libcxx-ohos/include/c++/v1/string",
        "llvm/lib/aarch64-linux-ohos/libc++_shared.so",
        "sysroot/usr/lib/aarch64-linux-ohos/libc.so"
    )
    val sdk = sdkRoots.asSequence()
        .map(String::trim)
        .filter(String::isNotEmpty)
        .map { File(it).let { path -> if (path.isAbsolute) path else repositoryDir.resolve(path.path) } }
        .flatMap {
            sequenceOf(it, it.resolve("native"), it.resolve("default/openharmony/native"), it.resolve("sdk/default/openharmony/native"))
        }
        .firstOrNull { root ->
            val manifest = root.resolve("oh-uni-package.json")
            manifest.isFile && nativeFiles.all { root.resolve(it).isFile } &&
                (compileApi == null || (JsonSlurper().parse(manifest) as? Map<*, *>)?.get("apiVersion").toString().toIntOrNull() == compileApi)
        }
        ?.toPath()?.toRealPath()?.toFile()

    val sdkHint = "未找到完整的 ARM64 Native SDK。可配置 local.properties 的 harmony.sdk.dir，" +
        "或通过鸿蒙 Gradle 工程的 installNativeSdk 任务安装"
    return when {
        sdk != null -> {
            extras.set("rachel.harmony.nativeSdk", sdk.path)
            report("[PASS] OpenHarmony Native SDK — $sdk")
            sdk
        }
        !required -> {
            report("[WARN] OpenHarmony Native SDK — $sdkHint")
            null
        }
        configuredRoots.isEmpty() && !managed.exists() -> managed.also {
            extras.set("rachel.harmony.nativeSdk", it.path)
        }
        else -> throw GradleException("[ERROR] OpenHarmony Native SDK — $sdkHint")
    }
}
