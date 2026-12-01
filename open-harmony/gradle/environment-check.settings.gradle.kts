import java.io.File
val repositoryDir = if (settingsDir.resolve("libs.versions.toml").isFile) settingsDir else settingsDir.parentFile
val extras = gradle.extensions.extraProperties

val os = System.getProperty("os.name")
val arch = System.getProperty("os.arch").lowercase()
if (!os.startsWith("Windows", ignoreCase = true) || arch !in setOf("amd64", "x86_64")) {
    throw GradleException("[ERROR] OpenHarmony — 当前 ohos_arm64 工具链支持 Windows x64 宿主，检测到 $os / $arch")
}

val sdkRoots = listOfNotNull(
    providers.gradleProperty("harmony.sdk.dir").orNull,
    if (extras.has("harmony.sdk.dir")) extras.get("harmony.sdk.dir") as String else null,
    providers.environmentVariable("OHOS_NATIVE_SDK").orNull,
    providers.environmentVariable("DEVECO_SDK_HOME").orNull,
    providers.environmentVariable("ProgramFiles").orNull?.let { "$it/Huawei/DevEco Studio/sdk" }
)
val nativeFiles = listOf(
    "llvm/bin/clang.exe",
    "llvm/bin/clang++.exe",
    "llvm/bin/llvm-readobj.exe",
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
    .firstOrNull { root -> nativeFiles.all { root.resolve(it).isFile } }
    ?.canonicalFile
    ?: throw GradleException(
        "[ERROR] OpenHarmony Native SDK — 未找到完整的 ARM64 Native SDK。请配置 local.properties 的 harmony.sdk.dir，" +
            "或设置 OHOS_NATIVE_SDK / DEVECO_SDK_HOME"
    )

extras.set("rachel.harmony.nativeSdk", sdk.path)
println("[PASS] OpenHarmony Native SDK — $sdk")
