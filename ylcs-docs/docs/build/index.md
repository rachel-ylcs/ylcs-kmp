---
description: 从 Settings、模块模板到运行、分发与 Maven 发布，了解 Rachel 的 Gradle 构建体系。
---

# 构建体系

Rachel 用 Gradle 组织多平台工程。Settings 决定哪些工程参与构建，各模块的 `rachel {}` 声明目标和源集，运行与发布任务通过模块脚本把编译结果接入开发和交付流程。

## 从哪里开始

| 要做的事 | 对应文档 |
| --- | --- |
| 准备 JDK、Wrapper 或平台 SDK | [开发环境](../start/environment.md) |
| 在仓库中新增模块，或在独立项目接入 Rachel | [插件与模板](plugins.md) |
| 配置平台目标、源集、依赖与原生资源 | [模块 DSL](dsl.md) |
| 查运行任务、安装包、部署目录和 Maven 发布 | [产物与发布](artifacts.md) |
| 维护上游依赖的 Native Compose 或 OpenHarmony 移植 | [平台移植](../native/adaptation.md) |

## 构建如何接起来

1. **Settings。** 根 `settings.gradle.kts` 用 `includeBuild("build-logic")` 加载构建插件，通过内部插件 `ylcs.repository` 注册版本目录、仓库配置和模块。`nativeCompose {}`、`harmony {}` 按移植开关注册相关工程。
2. **模块。** `build.gradle.kts` 选择一个 Rachel 模板，声明平台、源集关系、依赖和需要启用的打包能力。模块目标决定编译和解析的依赖变体。
3. **执行。** Gradle 根据宿主和 SDK 注册任务。`runs {}` 配置开发运行，`artifacts {}` 把编译、链接或分发任务的输出接进发布别名。
4. **交付。** 应用分发、框架 Maven 工件、上游移植发布和文档站各有独立流程，分别核对产物与实际消费者。

| 位置 | 首先查看什么 |
| --- | --- |
| `libs.versions.toml` | Rachel、Kotlin、Compose 插件及上游依赖版本 |
| `settings.gradle.kts` | Java 工具链、Android/iOS 配置、发布默认值、模块清单 |
| `build-logic/public-plugin` | 对外 Gradle 模板和模块 DSL |
| `build-logic/repository-conventions` | 仓库 Settings、工具链和平台任务接入 |
| `native-compose/`、`open-harmony/` | 两套移植的构建入口与验证工程 |
| `ylcs-adaptation/` | 上游依赖的适配源码与补丁 |

## 按目标检查任务

只构建普通 Android、JVM 或 Web 目标时，可以先关闭本地 Native Compose 与鸿蒙移植，核对示例模块实际注册的任务。

```bash title="从仓库根目录查询示例模块任务"
./gradlew -Prachel.native.compose=false -Prachel.harmony=false :ylcs-app:gallery:tasks --all
```

Windows PowerShell 使用 `.\gradlew.bat`。同名 `-P` 属性覆盖根目录 `local.properties` 中的设置。排查平台任务时，同时确认 Settings 的移植开关和模块的目标声明。
