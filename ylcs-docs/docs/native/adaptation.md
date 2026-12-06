# Native Compose 与 OpenHarmony

Rachel 使用根版本目录同时选择两套移植的上游版本，下载的原始源码和归档共用 `vendor/upstream/`。平台工具链和构建结果各自保存在 `vendor/` 下。

| 任务 | Native Compose | OpenHarmony |
| --- | --- | --- |
| 本地启用开关 | `rachel.native.compose` | `rachel.harmony` |
| 自有 KMP 模块 | `nativeDesktopTarget = true` | `harmonyTarget = true` |
| 平台源码集 | `nativeDesktopMain`、`windowsMain`、`linuxMain`、`macosMain` | `harmonyMain` |
| 独立工程桥插件 | `love.yinlin.native-bridge` | Settings 使用 `love.yinlin.harmony-bridge.settings`，消费模块使用 `love.yinlin.harmony-bridge` |

用 `project(...)` 消费的自有模块在原项目内增加 target，并一起维护公共代码与平台实现。要补齐 Maven 上游库缺失的目标，在 `ylcs-adaptation/<group>.<artifact>/src/` 增加平台 `actual`，需要改动上游源码时，在同一模块的 `patch/` 保存补丁。消费模块保留原来的 Maven 依赖声明。

Native Compose 可以随根 Gradle Sync 准备上游，也可以运行 `./gradlew -p build-logic :repository-conventions:prepareNativeSources`。鸿蒙应用和库的任务会自动准备上游，也可以单独运行 `./gradlew prepareHarmonySources`。Windows 使用 `gradlew.bat`。

每套移植通过四个 `verification` 工程核对项目依赖、Maven 发布与消费、Dokka。鸿蒙应用通过统一模板提供 `harmonyRunDebug`、`harmonyRunRelease` 和 `harmonyPublish`，显式 Ability 入口和 HAP 配置留在应用模块。

DevEco Studio 直接打开 `ylcs-app/harmony-app/hap`。构建时，Hvigor 会先调用 Gradle 准备当前模式的 Kotlin 原生库、桥接源码和 Compose 资源，再从这个源码工程打包。

鸿蒙库用 `compileKotlinOhosArm64` 验证编译。应用用 `linkDebugSharedOhosArm64` 或 `linkReleaseSharedOhosArm64` 验证链接，用 `assembleOhosArm64Debug` 或 `assembleOhosArm64Release` 打包。`harmonyHostTest` 在支持 Desktop 的鸿蒙模块上运行宿主 JVM 测试。运行、签名及各任务的完整路径见仓库适配指南。

- [共同的适配、SDK、发布与验证规范](https://github.com/rachel-ylcs/ylcs-kmp/blob/main/ADAPTATION.md)
- [Native Compose 上游同步与桥插件](https://github.com/rachel-ylcs/ylcs-kmp/blob/main/native-compose/README.md)
- [OpenHarmony 上游同步与桥插件](https://github.com/rachel-ylcs/ylcs-kmp/blob/main/open-harmony/README.md)
