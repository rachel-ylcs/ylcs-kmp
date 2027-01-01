---
description: 区分开发运行、应用分发、Maven 工件和文档站发布，并找到当前任务入口。
---

# 产物与发布

## 查找应用任务

下表列出仓库中的任务。使用时补上 Gradle 模块路径，例如 `:ylcs-app:web-app:webArtifact`。

| 平台 | 模块 | 开发入口 | 分发或发布入口 |
| --- | --- | --- | --- |
| Android | `android-app` | `androidPackage` 生成调试 APK | `androidArtifact`、`androidPublish` 复制 Release APK |
| iOS | `ios-app` | 在 macOS 用 Xcode 打开 `xcode/iosApp.xcodeproj` | 用 `iosApp` scheme 归档，由 Xcode 调用 Gradle 构建 Kotlin framework |
| JVM Desktop | `desktop-app` | `desktopRunDebug`、`desktopRunRelease` | `desktopArtifact`、`desktopPublish` |
| Native Compose Desktop | `native-desktop-app` | `nativeDesktopRunDebug`、`nativeDesktopRunRelease` | `composeDistribution` 生成完整目录，`nativeDesktopArtifact`、`nativeDesktopPublish` 导出 ZIP |
| OpenHarmony | `harmony-app` | `runOhosArm64Debug`、`runOhosArm64Release` | `assembleOhosArm64Release` 打包，`harmonyPublish` 导出 HAP |
| Web | `web-app` | `webRun` 为 Wasm，`webJsRun` 为 JS | `webArtifact`、`webPublish` 导出浏览器静态分发 |
| 原生服务端 | `server` | `serverRunDebug`、`serverRunRelease` | `serverPublish` 导出 Linux Release 可执行程序 |

Native Compose 桌面交付需要完整分发目录中的 Compose 资源、ICU 和平台运行数据。鸿蒙的签名与设备环境见[平台移植](../native/adaptation.md)。服务端的工作目录和外部配置见[运行与打包](../start/run-package.md)。

## 导出配置

`artifacts {}` 接收模板提供的文件或目录 Provider，Gradle 会沿 Provider 找到上游的生产任务。

| 方法 | 用途 |
| --- | --- |
| `copy` | 复制单文件，例如 APK、原生桌面 ZIP 或服务端程序 |
| `zip` | 归档产物目录，例如 Web 静态资源 |
| `sync` | 把分发目录同步到指定位置，例如在线示例 |
| `aggregate` | 给一组导出任务提供一个统一入口 |

仓库的应用导出通常使用 `C.root.outputs`，任务脚本里定义具体文件名。安装包签名、发布渠道和部署参数由对应平台或工作流负责。

## Maven 工件与移植验证

框架库与上游适配库各自发布 Maven 元数据、目标变体和工件。自有模块按仓库路径生成坐标，例如 `ylcs-module/compose/image/view` 对应 `love.yinlin.compose.image:view`。上游适配坐标保留原 `groupId` 和 `artifactId`，命名与版本规则见 [ADAPTATION.md](https://github.com/rachel-ylcs/ylcs-kmp/blob/main/ADAPTATION.md#maven-发布)。

KAR 发布流程使用 Gradle Module Metadata 描述 Native、JS 与 Wasm 的 `.kar.xz` 工件，JVM 与 Gradle 插件使用 JAR，Android 使用 AAR。验证时应通过独立消费工程解析目标变体并编译公开 API。仓库的发布工作流先暂存各宿主工件并验证最终 Maven 仓库，再执行签名和上传。库发布的可用任务以模块配置及 `.github/workflows/publish.yml` 为准。

## 独立构建文档站

手写指南可以独立构建。线上发布还会汇入 Gallery、ModernScreen、通用 Dokka 和 OpenHarmony Dokka 产物。两者的维护入口见[文档工程](../appendix/docs.md)。

```bash title="严格构建手写指南"
mkdocs build --strict -f ylcs-docs/mkdocs.yml
```

构建导航中的源文档是 `ylcs-docs/docs/build/*.md`，MkDocs 会生成 `/build/`、`/build/plugins/` 等页面。
