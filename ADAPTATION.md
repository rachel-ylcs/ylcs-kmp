# KMP 移植维护准则

本文记录 Native Compose 与 OpenHarmony 的维护入口、发布约定和验收条件。两套隔离构建从 `ylcs-adaptation/` 读取外部依赖的适配声明、源码和补丁。上游及构建输出由 `vendor/` 管理。

## 长期准则

1. 统一准备上游、解析依赖、编译和桥接。根版本目录提供版本，内部实现集中在构建逻辑与两套移植工程。
2. 每套 `verification` 只保留 `local-producer`、`maven-producer`、`global-consumer`、`dokka-producer`。
3. 外部库的 `actual`、补丁和 cinterop 在 `ylcs-adaptation` 维护，参与编译、IDEA 导入、Dokka 和 Maven。
4. 用 `local.properties` 中的 `rachel.native.compose` 和 `rachel.harmony` 控制各自的环境检查和构建接入。
5. 自有模块在自身的构建脚本声明目标，在 `commonMain` 沿用正常依赖声明。
6. 移植维护 CI 检查上游、桥接和四工程。业务应用的 CI 验收 HAP 和交互。依赖方向从业务工程指向移植工程。
7. 适配发布保留完整上游 groupId 和 artifactId，版本为 Rachel 版本加六个小写字母。自有模块跟随 Rachel 版本。
8. 使用支持的 Kotlin KAR 归档和新发布坐标。JVM 插件按 Gradle 插件机制提供标记和 JAR，Android 提供 AAR。
9. 第三方可登记自己的适配目录，补齐上游缺失目标，消费方继续使用原 Maven 坐标。
10. 普通库与应用统一使用 `KotlinMultiplatformTemplate`。自有模块以 `harmonyTarget = true` 接入，应用沿用同一写法。模板根据 HAP 项目结构提供 `harmonyRunDebug`、`harmonyRunRelease` 和 `harmonyPublish`，业务脚本仍可增加自己的任务。

## 维护入口

### 先区分项目依赖和上游 Maven 依赖

按消费方能否把依赖的源码和构建纳入当前工程一起维护，决定平台代码放在哪里。Rachel 插件的作者和插件使用者都遵循同一规则。

| 依赖如何进入构建 | 如何增加平台 |
| --- | --- |
| 可直接维护、通过 `project(...)` 消费的 KMP 模块，例如 `ylcs-module:core` | 在原模块增加目标和源集。可以同时修改 `commonMain` 的公共实现和 `expect`，再实现对应的 `actual`。公共代码与平台代码随原模块一起编译、调试和发布。 |
| 通过 Maven 坐标消费其既有发行工件的上游模块，例如 `io.ktor:ktor-client-core` | 有上游工件的平台继续使用上游发行物。缺少所需平台时，在独立适配目录准备所选版本的上游源码，补齐相应源集，必要时给构建工作区中的源码应用补丁，再共同编译出该平台的工件。消费者保留原 Maven 依赖声明，桥插件在该目标上选用适配项目或适配发布物。 |

已发布的 Maven 工件无法由消费方增添目标、源码集或 `actual`。补丁和平台实现需要随该版本的上游源码一同编译。模块作者是谁、源码是否开源、平台实现是否写成 `actual`，都无法改变消费方手中这份依赖的构建方式。自有项目即使也发布到 Maven，在本仓库经 `project(...)` 消费时仍在原项目内增加平台。

已登记的桌面 Compose 与 Skiko 移植把 Windows、Linux 和 macOS 作为同一套发行目标。该规则在 macOS 上也选择 Rachel 的工件，并把仍然适用的上游 macOS 源码编进去。规则覆盖的范围由桥插件声明。Android、JVM、iOS 等未被规则覆盖的目标照常解析上游工件。

### 维护外部依赖的适配

外部依赖的日常适配从 `ylcs-adaptation/<上游 groupId>.<上游 artifactId>/` 开始。每个模块通过 Gradle DSL 声明上游依赖和适用的平台。平台源码、模块级补丁、必要的 C/C++ 和 cinterop 定义随模块进入 Git。

以 Skiko 为例，目录可以这样组织。

```text
ylcs-adaptation/org.jetbrains.skiko.skiko/
├── patch/
│   ├── common/
│   ├── native/
│   └── harmony/
└── src/
    ├── adaptationMain/kotlin/
    ├── nativeDesktopMain/kotlin/
    ├── windowsMain/kotlin/
    ├── linuxMain/kotlin/
    ├── macosMain/kotlin/
    └── harmonyMain/kotlin/
```

目录名符合 `<group>.<artifact>` 时，Settings 按目录和根版本目录识别上游。普通模块可以省略构建脚本。只在需要声明额外配置时写 `adaptation { ... }`。已有移植规则可直接重编译上游库。只有模块文档需要维护时，可以保留 `MODULE.md` 供 Dokka 使用。

`nativeDesktopMain` 由 Windows、Linux 和 macOS 共用。桌面 Native 与鸿蒙共同维护的实现放在 `adaptationMain`。桌面 Compose 将上游 Native 代码和对应适配一起接入 `nativeDesktopMain`。鸿蒙将共享实现接入 `adaptationMain`，上游直接调用的 XML 解析器接入调用方所在的 `nativeMain`。Animation Graphics 的补充 API 在两套构建中都接入 `commonMain`。

```kotlin
import love.yinlin.adaptation.adaptation

adaptation {
    harmony()
}
```

显式 `upstream` 接受 `"group:artifact"` 或版本目录的库别名。在正常的项目脚本里可以直接使用 `upstream(libs.compose.material3.windowSizeClass)`。坐标由目录名确定时，也可以用 `upstream(libs.versions.cmp)` 核对版本。作为适配声明加载的短脚本可以用 `upstream(libs.findLibrary("compose-material3-windowSizeClass").get())`。模块补丁放在 `patch/native/`、`patch/harmony/` 或 `patch/common/`，以 LF 保存。

通用适配会加载 `src/<源集>/cinterop/*.def` 及相邻头文件。同名定义优先使用最具体的源集。额外的本地库编译或特殊源码布局可以在该适配模块的 Gradle 脚本内声明。

`native-compose/upstream/` 下的两份 `*-origins.json` 保存现有 Skiko 和 Compose 适配中借用源码的历史出处。新增原创 `actual` 或模块补丁只需按模块目录规范提交。通用适配任务从所选源码归档和实际应用的补丁生成上游坐标及 SHA-256，并随 sources JAR 打包。借用其他项目的代码时，在对应源文件或模块的许可说明中保留原始出处和版权。

上游已经声明 `expect` 时，优先在适配源码集中补上 `actual`。上游已经有同签名实现时，优先通过源码集选取当前目标所需的实现，避免把两份 `actual` 编入同一目标。需要修改共享实现、增加平台扩展点或在混合文件中移除旧实现时，使用最小的模块补丁。升级时随对应上游文件复核补丁。

由真实的 Kotlin 编译模型连接上游 `expect`、仓库内的 `actual` 及各级中间源码集。IDEA 导入会先准备上游源码和应用补丁。导入后可以从消费方跳转到上游声明，并沿 `expect` 定位仓库内的 `actual`。鸿蒙源集的 `platform.harmony.*` 和 cinterop 随同 Kotlin 模型导入。Dokka 读取同一套源码关系，并对适配源码和上游源码使用各自的源链接。

鸿蒙 SDK 的原始 C 声明由 `ylcs-adaptation/org.jetbrains.kotlin.kotlin-native-platform` 维护，包名为 `platform.harmony.*`，供工具链和第三方移植使用。框架的鸿蒙能力位于 `ylcs-module:platform:native:harmony`，公开 Kotlin 接口位于 `love.yinlin.platform.harmony.*`。

- `core` 提供原生文件、目录和 XComponent 表面事件等 Kotlin 接口。
- `napi` 管理 ArkTS 值、作用域、强引用、回调和 Promise。临时值 `ArkValue` 只在当前作用域有效，跨调用时用 `ArkReference`，释放时调用 `close()`。原生入口通过 `HarmonyNativeModule.install` 交接环境与导出对象。
- `arkts` 提供系统和应用 ArkTS 模块加载，以及 URI、Picker、Ability 等有类型的绑定。对于应用私有模块，使用 `ArkModuleSource.Application(path, moduleInfo)`；对应导出由 HAP、HAR 或 HSP 提供，并需按鸿蒙构建配置保留动态加载的模块。

功能模块负责业务逻辑和平台实现的生命周期。平台库负责共享的原生资源管理、跨语言调用以及系统 API 的参数和结果转换。以 Picker 为例，平台绑定负责调用系统选择器并返回 URI，图片筛选、空选择的处理和文件读写由功能模块决定。Context 持有 UIAbility 上下文并管理解绑，具体的 ArkTS 组件和窗口宿主由使用它们的功能模块管理。阻塞或挂起期间持有 Kotlin 值，或者通过 `ArkReference.withValue` 在所属 ArkTS 线程重新开启作用域。

### 桥插件自适应适配

Native 与 Harmony 桥插件应支持第三方工程维护自己的适配库。以 Room 为例，使用者可以在自己的仓库中创建 `ylcs-adaptation/androidx.room.room-runtime/`，声明上游坐标 `androidx.room:room-runtime`、所用版本和适用平台，并按同一规范提供平台源码、cinterop 定义及所需补丁。适配模块的登记、构建和消费均可在使用者的工程内完成。

- 桥插件提供稳定的本地适配登记入口。使用者沿用完整上游 `groupId:artifactId` 和平台源码集约定，例如 `nativeDesktopMain`、`windowsMain`、`linuxMain`、`macosMain` 和 `harmonyMain`。工具链、上游源码准备、编译接线及本地依赖替换由桥接系统处理。
- 消费模块继续在 `commonMain` 声明正常的上游依赖。桥插件只在适配覆盖的目标上进行重定向，并优先选用工程内已登记且版本匹配的适配模块。其余目标沿用常规依赖解析，Rachel 已发布的适配工件仍可作为匹配目标的 Maven 来源。
- 适配作者负责平台实现、补丁以及库专有的构建需求。桥插件把已有规则应用到登记的任意上游坐标，并把源码集和依赖关系接入 Gradle 与 IDEA 模型。新增适配的验收使用 Rachel 发布清单之外的坐标，由独立工程编译本地适配，核对目标上的项目依赖替换以及其他目标的上游 Maven 解析。

独立项目和 Rachel 仓库都在 `settings.gradle.kts` 中登记适配目录，约定目录的直接子目录均为 `<group>.<artifact>` 模块。`love.yinlin.adaptation.settings` 提供 `adaptations` 设置 DSL。插件从版本目录查找上游库及其固定版本，根据 `src/` 和 `patch/` 中的平台目录识别目标。通常在模块目录中放入 `actual` 和补丁即可，插件自动生成 Kotlin 项目。库有额外构建需求时，模块可添加自己的 `build.gradle.kts` 并应用 `love.yinlin.adaptation`。鸿蒙设置入口使用补丁 KGP。已有上游准备配方也通过这个注册表绑定 Gradle 项目。

单个平台源码集只启用相应目标。`nativeDesktopMain` 启用三个桌面目标。`adaptationMain` 可以用于桌面 Native 和鸿蒙。上游已有可复用的跨平台实现时，可以在模块的 `adaptation { ... }` 中单独一行声明 `harmony()`，并按需用 `sourcesArtifact` 和 `upstreamSources` 指定源码工件及源集，无需新增占位源码。已登记的上游构建配方也可以直接重编译上游。只有模块文档的目录由已有配方接入 Dokka，文档本身不会在其他平台创建新的替换路由。

```kotlin
plugins {
    id("love.yinlin.adaptation.settings")
}

adaptations {
    directory("ylcs-adaptation")
}
```

独立鸿蒙构建用 `love.yinlin.harmony-bridge.settings` 代替上例的 Settings 插件，并指定提供鸿蒙桥的 Rachel 发行版本。继续用 `adaptations { directory("ylcs-adaptation") }` 登记本地适配。消费模块在 `plugins` 中声明 `org.jetbrains.kotlin.multiplatform` 和 `love.yinlin.harmony-bridge`，版本由 Settings 插件提供。插件解析和依赖解析仓库都需包含 Maven Central。

工具链可先在对应版本的 Rachel 仓库执行 `./gradlew -p open-harmony prepareToolchain`。Settings 插件默认从消费工程的 `vendor/open-harmony/` 查找已准备的编译器及 Native SDK 数据。复用现有安装时，在消费工程的 `local.properties` 中用 `harmony.toolchain.dir` 指向包含 `dist/` 的工具链工作区，用 `harmony.konan.data.dir` 指向 Konan 数据目录。`rachel.harmony=false` 跳过鸿蒙工具链检查和目标接入。

## 构建与消费边界

- 根 [版本目录](libs.versions.toml) 是上游版本的唯一来源。升级时更新版本目录，并在需要时修订少量模块补丁和适配，再通过同一套入口同步、构建及验证。
- `vendor/` 保存共享的原始源码和归档、工具链、生成的源码工作区、本地 Maven 仓库和验证输出，并由 Git 忽略。桌面、鸿蒙各自的内部源码准备、编译器补丁和工具链规则由 [native-compose](native-compose/README.md)、[open-harmony](open-harmony/README.md) 及 [build-logic](build-logic/) 管理。
- `public-plugin` 提供稳定的项目 DSL。仓库接入和环境检查由 `repository-conventions` 维护。两套重定向分别由 `native-bridge` 和独立的 `harmony-bridge` 管理。工件清单、源码接线、依赖替换和发布元数据由构建工具生成。
- Settings 统一读取 `local.properties` 的 `rachel.native.compose` 和 `rachel.harmony`，控制环境检查、隔离构建和 `nativeCompose { ... }`、`harmony { ... }` 下的模块加载。Gradle 的同名 `-P` 属性覆盖本地文件。只构建普通目标时可以同时传入 `-Prachel.native.compose=false` 和 `-Prachel.harmony=false`。桥插件按开关和模块意图处理依赖。
- 消费模块通过 `nativeDesktopTarget = true` 或 `harmonyTarget = true` 选择目标，并在 `commonMain` 声明上游坐标。鸿蒙目标由隔离的补丁 KGP 注册，源码使用 `harmonyMain`，系统接口从 `platform.harmony.*` 引入。`ylcs-app/harmony-app` 通过 `:ylcs-app:app:portal` 启动正式应用。
- 自有模块的鸿蒙接入由 `gradle/harmony` 自动发现。它消费 `open-harmony` 的移植工作区，并保留 `project(...)` 的原路径。移植工作区及四工程验证独立于自有模块和业务应用。
- OpenHarmony 的桥接规则和 Maven 发布清单从现有构建配方、根版本目录及可发现的适配模块生成。内置 Maven 规则校验请求的上游版本，拒绝将较新的版本请求降级到旧移植工件。

### 自有模块与鸿蒙应用

在普通 `rachel.multiplatform` 中设置 `harmonyTarget = true`，在原模块的 `src/harmonyMain/kotlin` 实现平台代码。项目依赖沿用 `projects.*` 或 `project(...)`，实际在鸿蒙使用的自有依赖也需要启用鸿蒙目标。使用原有的 `commonMain` 声明第三方 Maven 依赖。

自有模块把 `.def` 放在 `src/<源集>/cinterop/`。模板沿 Native 目标主编译的源集关系自动注册绑定，使用文件名作为绑定名称，并加入相邻的 `cpp/` 头文件目录。只供鸿蒙使用的定义放在 `harmonyMain`。多个目标共用的定义放在它们都继承的父源集，各平台链接参数可写在同一个 `.def` 中。同一目标编译范围内的定义文件名必须唯一。

需要补充头文件路径或编译选项时，继续用 `interop` 中的 `cpp("example") { ... }` 配置已有绑定。若 `src/harmonyMain/cpp` 包含 `CMakeLists.txt`，模板会用 OpenHarmony SDK 构建 ARM64 静态库。用 `interop { harmony { sources("src/nativeMain/cpp") } }` 声明共享 C/C++ 目录，模板会将其作为构建输入并通过 `RACHEL_CPP_SOURCE_DIRS` 提供给 CMake。通过 `.def` 的 `staticLibraries` 声明需要加入 KLIB 的归档。编译模块后，根工程的 IDEA 导入会读取生成的鸿蒙绑定。

正式鸿蒙 Dokka 汇总包含已开启鸿蒙且应用 Dokka 的自有库和上游适配库。自有库按 `ohosArm64` 主编译的源集关系生成文档，包含 `harmonyMain` 及其父源集。

鸿蒙应用沿用同一模板，在自己的 `hap/` 下维护清单、ArkTS 页面和显式的 Ability 入口。模板打包时提供 `ComposeAbility`，应用的 `EntryAbility.ets` 继承它，并在 `module.json5` 中声明。Compose 内容在 Kotlin 中通过场景的 `setContent` 接入，应用可继续声明自己的 Ability。应用入口可参考 [harmony-app](ylcs-app/harmony-app/)。

SDK 通过 `repository.rachel.harmony` 配置，当前共享配置位于 [SDK 设置](open-harmony/gradle/sdk.settings.gradle.kts)，使用 API 26 编译并作为目标，最低声明 API 23。

从仓库根目录运行 Gradle。Windows 使用 `gradlew.bat`，其他系统使用 `./gradlew`。

### 模块直接引用上游源码

在启用 Rachel 仓库约定的模块中，用 `upstreamSource("sdl")` 取得由根版本目录选定并准备好的 SDL3 源码。原始归档缓存在 `vendor/upstream/`，Picker 和 Native Compose 使用同一个 `vendor/native-compose/g/<hash>/sdl/source`。以后接入其他上游源码时，在构建逻辑中集中登记同步配方，消费模块仍通过同一个 DSL 按名称获取。

```kotlin
import love.yinlin.gradle.upstreamSource

rachel {
    multiplatform {
        val sdl by lazy { upstreamSource("sdl") }
        interop {
            desktop { cpp(sdl) }
            native { sources { sdl } }
        }
    }
}
```

Gradle Sync 在配置声明了上游源码的模块时准备目录。开启 Native Compose 时复用 Settings 已准备好的工作区，关闭时按需同步 SDL3。两条路径共用同一套源码准备规则和工作区锁。桌面 JNI 和 Kotlin/Native 的 CMake 任务通过 `RACHEL_CPP_SOURCE_DIRS` 跟踪并接收源码目录，各自编译 SDL3。Kotlin/Native 的 cinterop 将 Picker 私有的静态库放入 KLIB，SDL 符号保留在静态库内部，供 Picker 和 Native Compose 在同一个程序中独立使用。

桌面 Native Picker 打开独立的系统文件对话框，因而可在没有 Compose 窗口的应用中使用。Maven 发布由 Windows 和 Linux runner 生成各自的静态库，macOS runner 将它们与本机生成的静态库一同用于发布。

## Maven 发布

对外发布的 Project 插件包括 `love.yinlin.native-bridge`、`love.yinlin.harmony-bridge`、`love.yinlin.rachel` 和 `love.yinlin.adaptation`。独立构建的两个 Settings 入口 `love.yinlin.adaptation.settings` 与 `love.yinlin.harmony-bridge.settings` 由 `adaptation-registry` 提供。桌面源码构建和 IDE 的内部接线由仓库直接调用，不发布插件标记。

移植工件坐标采用 `love.yinlin.adaptation.<平台>.<完整上游 groupId>:<上游 artifactId>:<rachel 版本>-<六码>`。

| 上游坐标 | 移植坐标示例 |
| --- | --- |
| `org.jetbrains.skiko:skiko` | `love.yinlin.adaptation.native.org.jetbrains.skiko:skiko:3.7.3-abcdef` |
| `org.jetbrains.compose.foundation:foundation-layout` | `love.yinlin.adaptation.native.org.jetbrains.compose.foundation:foundation-layout:3.7.3-abcdef` |
| `org.jetbrains.androidx.navigation3:navigation3-ui` | `love.yinlin.adaptation.harmony.org.jetbrains.androidx.navigation3:navigation3-ui:3.7.3-uvwxyz` |

同一套移植的工件共用一个版本。按键名排序该套实际使用的上游版本组合，计算 SHA-256，再确定性地映射为六个小写字母。完整摘要写入内部发布清单，用于校验短码碰撞和可重现性。框架和业务库使用根目录的 `rachel` 版本。同一 GAV 对应唯一工件内容，上游版本组合不变时，适配改动随下一次 Rachel 版本发布。坐标注册表同时驱动桥插件、元数据和发布。

Kotlin 2.5.0 的新 KMP Native、JS 和 Wasm 发布使用 KGP 生成的 `.kar.xz`。JVM 和 Gradle 插件使用 JAR，Android 使用 AAR。按发布规则提供 POM、Gradle Module Metadata、源码、文档和签名。切换时以新坐标和新移植格式为发行基线。正式发布要求归档和元数据覆盖声明的全部目标。

桌面三宿主各提供本机目标的二进制和 cinterop。共享 CInterop 元数据从 `native_targets` 覆盖其完整 `commonizer_native_targets` 的 KLIB 取得。合并器统一源码归档的文本换行，保留各宿主的 Skia 来源记录，并为最终 KAR 和源码包重算 Gradle Module Metadata 的校验和。

## 验证和 CI

桌面和鸿蒙各自在 `verification/` 中保留四个维护验证工程。

| 工程 | 验收 |
| --- | --- |
| `local-producer` | 以真实的上游源码和仓库适配编译一个可通过项目依赖调用的接口 |
| `maven-producer` | 通过正式发布逻辑将最小库发布到专用的本地 Maven 仓库 |
| `global-consumer` | 调用本地和 Maven 的接口，分别核对组件身份、Maven 归档和目标变体 |
| `dokka-producer` | 生成可定位到实际适配源码的文档，并核对平台源码集 |

Maven 验证使用独立仓库和解析配置，分别核对项目替换与 Maven 工件。Native Compose Maintenance 和 OpenHarmony Maintenance 检查上游同步、桥接和四个工程。自有鸿蒙模块接线在 `ylcs-module:core` 验证，HAP、渲染和运行入口在 `ylcs-app:harmony-app` 验证。

发布工作流还用独立的 `global-consumer:verifyReleaseKar` 编译真实 Compose Material API。该工程从已验证的完整 Maven 仓库解析 Gradle Module Metadata，检查桥插件选中的发布坐标、目标变体及提取出的 KLIB。签名上传在这项验收通过后执行。

Native Compose 和 OpenHarmony 的发布暂存会生成包含 Dokka HTML 的 `-javadoc.jar`，Maven 导入会检查文档索引。CI 控制台省略 Dokka 链接解析警告，完整内容保留在该步骤的 Gradle 日志中。

网站分别生成通用 API 和 OpenHarmony API，页面顶部可以切换版本。两版的侧栏都按包名层级展示 `ylcs-module`，上游鸿蒙移植 API 可以从 OpenHarmony 首页的模块列表访问。
