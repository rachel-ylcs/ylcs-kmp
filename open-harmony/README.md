# Rachel OpenHarmony

本工程为 Kotlin/Native 提供 `ohosArm64`，对应 HAP 的 `arm64-v8a` ABI。日常模块适配、发布与验证统一见 [KMP 移植维护准则](../ADAPTATION.md)。

## 同步上游

在 IDEA 导入 Rachel 仓库或直接配置 `gradle/harmony` 时，Gradle 会检查源码、工具链和 Skiko 原生归档的准备结果。输入变化或产物缺失时，Gradle 通过一次 `prepareIdeInputs` 调用准备所需输入。已有的 Skiko 归档可由 Gradle 按任务输入复用。

Windows x64 和 Linux x64 使用根 Gradle Wrapper 和 JDK 25。准备任务也通过根 Wrapper 构建上游 Kotlin 源码。Skia 构建使用本机 Python 3。根 `local.properties` 的 `rachel.harmony=false` 关闭环境检查和接入。启用时可以自动探测已安装的 DevEco Studio SDK，也可用 `harmony.sdk.dir` 或环境变量 `OHOS_NATIVE_SDK` 指定。缺少 SDK 时，准备任务可以下载并校验配置中的官方版本。

单独维护移植工作区或在 CI 中提前准备时，可以执行同一个任务。

```bash
./gradlew -p open-harmony syncUpstream
```

在 Windows 上使用 `gradlew.bat`。同步按 [根版本目录](../libs.versions.toml) 准备补丁后的 Kotlin 工具链、平台 cinterop、Kotlinx、AndroidX、Ktor、Compose 和 Skiko。原始输入由根 `vendor/upstream/` 共享，鸿蒙编译器在 `vendor/open-harmony/g/<hash>/`。使用 `prepareToolchain` 可单独准备编译器，使用 `prepareComposeRuntime` 可准备 Compose 应用的输入并构建 Skiko。首次从源码构建 Kotlin 时，Gradle 会选用上游要求的 JDK 工具链。应用打包还需要 DevEco 命令行工具。

## 使用桥插件

独立工程在 Settings 应用 `love.yinlin.harmony-bridge.settings`，版本跟随所选的 Rachel 发行版。消费模块应用 `org.jetbrains.kotlin.multiplatform` 和 `love.yinlin.harmony-bridge`。插件和依赖仓库均需包含 Maven Central。可以在消费工程的 `local.properties` 配置 `harmony.toolchain.dir` 和 `harmony.konan.data.dir` 复用已准备的编译器及 Konan 数据。

Rachel 仓库的普通模块和应用通过统一模板启用鸿蒙目标。源码放在 `harmonyMain`，系统接口由 `platform.harmony.*` 提供。入口示例和 SDK DSL 见 [KMP 移植维护准则](../ADAPTATION.md#自有模块与鸿蒙应用)。
