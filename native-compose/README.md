# Rachel Native Compose

本工程为 Windows x64、Linux x64 和 macOS arm64 提供 Kotlin/Native Compose。日常模块适配、发布与验证统一见 [KMP 移植维护准则](../ADAPTATION.md)。

## 同步上游

使用根 Gradle Wrapper 和 JDK 25。Windows 使用 MSVC、Windows SDK 和 Ninja，Linux 使用桌面构建依赖，macOS 使用 Xcode。根 Gradle Sync 会准备当前版本组，也可单独执行以下任务。

```bash
./gradlew -p build-logic :repository-conventions:prepareNativeSources
```

在 Windows 上使用 `gradlew.bat`。准备任务按 [根版本目录](../libs.versions.toml) 选择 Kotlin、Compose、Skiko、SDL 和 ICU，读取 Skiko 绑定的 Skia SDK 版本，校验下载并应用补丁。原始输入在 `vendor/upstream/`，准备结果和构建输出在 `vendor/native-compose/g/<hash>/`。已有完整缓存时可使用 `--offline`。

在根目录的 `local.properties` 中设置 `rachel.native.compose=false` 可关闭本地 Native Compose 接入。

## 使用桥插件

独立消费工程在已有 Kotlin Multiplatform 模块上应用 `love.yinlin.native-bridge`，插件版本跟随所选的 Rachel 发行版。继续在 `commonMain` 声明标准 Compose 依赖。桥插件按目标选用桌面移植工件，并为桌面 Native 编译应用发布端的 Kotlin 编译选项。仅消费已发布工件时，构建依赖从 Maven Central 解析。

桌面应用入口、窗口 API 和分发任务见 [Rachel 开发向导](https://rachel-ylcs.github.io/ylcs-kmp/native/bridge/)。
