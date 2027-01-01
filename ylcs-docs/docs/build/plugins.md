---
description: 区分 Rachel 构建插件、仓库专用 Settings 约定和可选的平台桥接插件。
---

# 插件与模板

## 选择接入方式

| 使用场景 | 入口 |
| --- | --- |
| 在 Rachel 仓库里开发 | 根 Settings 已加载 `build-logic`。按相邻模块在 `modules {}` 注册路径，并用 `install(libs.plugins.rachel, ...)` 声明模块插件。 |
| 在独立项目使用 Rachel 模板 | 在模块的 `plugins {}` 应用 `love.yinlin.rachel`，使用与项目依赖匹配的插件版本。 |
| 消费已经发布的框架库 | 按模块坐标添加依赖，启用实际需要的平台目标。移植目标的依赖替换按平台桥接文档配置。 |

```kotlin title="独立项目的 settings.gradle.kts"
pluginManagement {
    repositories {
        mavenCentral()
        google()
        gradlePluginPortal()
    }
}
```

```kotlin title="独立项目中的最小 JVM 模块"
plugins {
    id("love.yinlin.rachel") version "{{ rachel_version }}"
}

repositories {
    mavenCentral()
}

rachel {
    jvm { }
}
```

仓库内的 `install(...)`、`projects.ylcsModule.*` 和 `love.yinlin.repository.C` 来自仓库接线。独立项目使用自己的 Gradle 版本目录、模块引用与输出路径，并按所选模板提供相关插件仓库与工具链。

## 模块模板

每个模块的 `rachel {}` 只选一个模板。需要组合多个目标时，在一个 `multiplatform {}` 中声明它们。

| 模板 | 典型用途 |
| --- | --- |
| `multiplatform {}` | 共享库、Compose 应用或同时支持多个平台的模块 |
| `jvm {}` | JVM 专用库、工具或桌面相关模块 |
| `js {}` | 只需要 Kotlin/JS 的模块 |
| `androidApplication {}` | Android 应用入口、签名和 APK 配置 |
| `androidLibrary {}` | 带 Android 或 NDK 能力的库 |
| `native {}` | 配置独立的 Kotlin/Native 目标 |
| `nativeLibrary {}` | 配置面向平台调用方的原生库 |
| `nativeExecutable {}` | 生成原生可执行程序，例如仓库的服务端 |

## 平台桥接

- `love.yinlin.native-bridge` 为 Native Compose Desktop 配置依赖替换、Compose 资源和原生分发。独立项目接线见 [Native Bridge](../native/bridge.md)。
- `love.yinlin.harmony-bridge.settings` 与 `love.yinlin.harmony-bridge` 分别用于独立鸿蒙工程的 Settings 和消费模块。仓库内由 Settings 接入隔离的鸿蒙工作区，模块通过 `harmonyTarget = true` 声明目标。详见 [Native Compose 与 OpenHarmony](../native/adaptation.md)。
- `love.yinlin.adaptation.settings` 与 `love.yinlin.adaptation` 用于上游依赖适配工程的发现与构建。维护入口见 [ADAPTATION.md](https://github.com/rachel-ylcs/ylcs-kmp/blob/main/ADAPTATION.md)。

选择模板后，继续阅读[模块 DSL](dsl.md)配置目标和依赖。
