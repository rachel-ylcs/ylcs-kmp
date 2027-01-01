---
description: 在 Rachel 模块中声明多平台目标、共享源集、依赖导出和原生构建输入。
---

# 模块 DSL

推荐从仓库里和目标相近的模块复制结构。常见的修改顺序是目标、源集、依赖，然后是入口与运行任务。

## 目标与源集

```kotlin title="仓库内的 Web 模块示例"
rachel {
    multiplatform {
        iosTarget = false
        desktopTarget = false
        webExecutable = true

        sources {
            webMain(commonMain) {
                lib(projects.ylcsApp.app.portal)
            }
            jsMain(webMain)
            wasmJsMain(webMain)
        }
    }
}
```

上述结构来自 `ylcs-app/web-app/build.gradle.kts`。`webExecutable` 声明浏览器可执行入口，`webMain(commonMain)` 显式建立共享层与父源集的关系。`jsMain` 和 `wasmJsMain` 共用 `webMain`，各自保留平台入口或互操作差异。

| 选项 | 作用 |
| --- | --- |
| `iosTarget`、`desktopTarget`、`webTarget` | 控制 iOS、JVM Desktop、Web 目标 |
| `nativeDesktopTarget` | 请求 Windows、Linux、macOS 的 Kotlin/Native 桌面目标。`windowsTarget`、`linuxTarget`、`macosTarget` 可逐个覆盖。 |
| `harmonyTarget` | 请求鸿蒙 `ohosArm64` 目标，平台代码放在 `harmonyMain`。应用额外使用 `harmonyApplication {}` 声明 HAP 信息。 |
| `sources {}` | 配置源集和它的父源集。目录在磁盘上存在时，也需要核对实际源集关系。 |

Native Compose 和 OpenHarmony 的目标还受仓库级开关、宿主环境和依赖变体限制。跨平台模块扩大目标前，检查它使用的项目依赖和上游工件是否也覆盖这些目标。[查看平台配置](../start/platforms.md)

## 依赖与公开 API

```kotlin title="区分实现依赖与 API 依赖"
import love.yinlin.gradle.ExportLib

// 以下写在模板的 sources { } 内。
commonMain {
    lib(
        projects.ylcsModule.core,
        ExportLib,
        projects.ylcsModule.compose.image.core,
    )
}
```

`lib(...)` 默认使用 `implementation`。同一次调用中，`ExportLib` 后面的依赖使用 `api`。当公开签名使用其它模块的类型时，检查对应依赖是否需要导出。测试库放在 `commonTest` 或对应平台测试源集。新增外部版本应更新根 `libs.versions.toml`。

## 资源、互操作与任务

| 要接入的内容 | 入口 |
| --- | --- |
| Compose 界面资源 | 模块的 `composeResources` 与所选平台分发配置 |
| 原生内嵌资源 | `src/<源集>/resources/` 自动收集，`resources {}` 可配置压缩。详见[内嵌资源](../native/resources.md)。 |
| Native CInterop | `src/<源集>/cinterop/*.def`，按目标的主编译源集解析 |
| 多个源集共用 C/C++ | 让各消费源集继承 `cppMain`，共享文件放在 `src/cppMain/cpp` 和 `src/cppMain/cinterop` |
| 对已有绑定添加 C/C++ 配置 | `interop {}`，细节见[平台与 FFI](../module/platform.md) |
| 本地运行、调试和工作目录 | `runs {}` |
| 发布文件、目录与任务聚合 | `artifacts {}`，详见[产物与发布](artifacts.md) |

完整的共享源集和 API 约定见[源集与 API](../module/sourcesets.md)。

`cppMain` 只承载共享 C/C++ 源码和 CInterop 定义。IDEA 同步时，模板把现有的 `src/cppMain` 导入为 IDEA 源码目录。预置源集 `cinteropMain` 用于多个 Kotlin/Native 目标共用的 Kotlin 互操作实现。模块通过 `cinteropMain(cppMain)` 接入共享 C/C++ 与 CInterop 定义，并显式声明哪些目标继承它。Desktop JVM 的 JNI 实现放在 `desktopMain`。

模板按主编译的继承关系注册 `.def`。有平台专用 CMake 入口时，模板通过 `RACHEL_CPP_SOURCE_DIRS` 将共享目录交给该入口。否则，模板以共享目录中的 `CMakeLists.txt` 为入口。只有一个源集使用的 C/C++ 和 `.def` 继续放在该源集目录下。
