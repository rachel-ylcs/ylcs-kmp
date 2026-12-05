# KMP 移植维护准则

本文记录 Native Compose 与 OpenHarmony 的维护入口、发布约定和验收条件。两套隔离构建从 `ylcs-adaptation/` 读取外部依赖的适配声明、源码和补丁。上游及构建输出由 `vendor/` 管理。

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
├── build.gradle.kts
├── patch/
│   ├── common/
│   ├── native/
│   └── harmony/
└── src/
    ├── nativeDesktopMain/kotlin/
    ├── windowsMain/kotlin/
    ├── linuxMain/kotlin/
    ├── macosMain/kotlin/
    └── harmonyMain/kotlin/
```

模块用完整的 `groupId:artifactId` 声明上游。两套构建用同一声明检查工件与平台，版本从根目录读取。现有模块补丁放在对应的 `patch/native/` 或 `patch/harmony/` 中，以 LF 保存。构建配方记录补丁对应的上游目录和源码集。

`native-compose/upstream/` 下的两份 `*-origins.json` 保存现有 Skiko 和 Compose 适配中借用源码的历史出处。新增原创 `actual` 或模块补丁只需按模块目录规范提交。通用适配任务从所选源码归档和实际应用的补丁生成上游坐标及 SHA-256，并随 sources JAR 打包。借用其他项目的代码时，在对应源文件或模块的许可说明中保留原始出处和版权。

上游已经声明 `expect` 时，优先在适配源码集中补上 `actual`。上游已经有同签名实现时，优先通过源码集选取当前目标所需的实现，避免把两份 `actual` 编入同一目标。需要修改共享实现、增加平台扩展点或在混合文件中移除旧实现时，使用最小的模块补丁。升级时随对应上游文件复核补丁。

由真实的 Kotlin 编译模型连接上游 `expect`、仓库内的 `actual` 及各级中间源码集。IDEA 导入会先准备上游源码和应用补丁。导入后可以从消费方跳转到上游声明，并沿 `expect` 定位仓库内的 `actual`。鸿蒙源集的 `platform.harmony.*` 和 cinterop 随同 Kotlin 模型导入。Dokka 读取同一套源码关系，并对适配源码和上游源码使用各自的源链接。

### 桥插件自适应适配

Native 与 Harmony 桥插件应支持第三方工程维护自己的适配库。以 Room 为例，使用者可以在自己的仓库中创建 `ylcs-adaptation/androidx.room.room-runtime/`，声明上游坐标 `androidx.room:room-runtime`、所用版本和适用平台，并按同一规范提供平台源码、cinterop 定义及所需补丁。适配模块的登记、构建和消费均可在使用者的工程内完成。

- 桥插件提供稳定的本地适配登记入口。使用者沿用完整上游 `groupId:artifactId` 和平台源码集约定，例如 `nativeDesktopMain`、`windowsMain`、`linuxMain`、`macosMain` 和 `harmonyMain`。工具链、上游源码准备、编译接线及本地依赖替换由桥接系统处理。
- 消费模块继续在 `commonMain` 声明正常的上游依赖。桥插件只在适配覆盖的目标上进行重定向，并优先选用工程内已登记且版本匹配的适配模块。其余目标沿用常规依赖解析，Rachel 已发布的适配工件仍可作为匹配目标的 Maven 来源。
- 适配作者负责平台实现、补丁以及库专有的构建需求。桥插件把已有规则应用到登记的任意上游坐标，并把源码集和依赖关系接入 Gradle 与 IDEA 模型。新增适配的验收使用 Rachel 发布清单之外的坐标，由独立工程编译本地适配，核对目标上的项目依赖替换以及其他目标的上游 Maven 解析。

独立项目和 Rachel 仓库都在 `settings.gradle.kts` 中登记适配目录，约定目录的直接子目录均为 `<group>.<artifact>` 模块。`love.yinlin.adaptation.settings` 提供 `adaptations` 设置 DSL。插件从版本目录查找上游库及其固定版本，根据 `src/` 和 `patch/` 中的平台目录识别目标。通常在模块目录中放入 `actual` 和补丁即可，插件自动生成 Kotlin 项目。库有额外构建需求时，模块可添加自己的 `build.gradle.kts` 并应用 `love.yinlin.adaptation`。鸿蒙设置入口使用补丁 KGP。已有上游准备配方也通过这个注册表绑定 Gradle 项目。

单个平台源码集只启用相应目标。`nativeDesktopMain` 启用三个桌面目标。目录仅有共享 Native 源码或公共补丁时，当前构建的平台可以接入这个适配。保留过渡构建声明的目录由已登记的上游配方管理。

```kotlin
plugins {
    id("love.yinlin.adaptation.settings")
}

adaptations {
    directory("ylcs-adaptation")
}
```

独立鸿蒙构建用 `love.yinlin.harmony-bridge.settings` 代替上例的 Settings 插件，并指定 Rachel 插件版本，例如 `id("love.yinlin.harmony-bridge.settings") version "3.7.3"`。继续用 `adaptations { directory("ylcs-adaptation") }` 登记本地适配。消费模块在 `plugins` 中声明 `org.jetbrains.kotlin.multiplatform` 和 `love.yinlin.harmony-bridge`，版本由 Settings 插件提供。插件解析和依赖解析仓库都需包含 Maven Central。

工具链可先在对应版本的 Rachel 仓库执行 `./gradlew -p open-harmony prepareToolchain`。Settings 插件默认从消费工程的 `vendor/open-harmony/` 查找已准备的编译器及 Native SDK 数据。复用现有安装时，在消费工程的 `local.properties` 中用 `harmony.toolchain.dir` 指向包含 `dist/` 的工具链工作区，用 `harmony.konan.data.dir` 指向 Konan 数据目录。`rachel.harmony=false` 跳过鸿蒙工具链检查和目标接入。

## 构建与消费边界

- 根 [版本目录](libs.versions.toml) 是上游版本的唯一来源。升级时更新版本目录，并在需要时修订少量模块补丁和适配，再通过同一套入口同步、构建及验证。
- `vendor/` 保存共享的原始源码和归档、工具链、生成的源码工作区、本地 Maven 仓库和验证输出，并由 Git 忽略。桌面、鸿蒙各自的内部源码准备、编译器补丁和工具链规则由 [native-compose](native-compose/README.md)、[open-harmony](open-harmony/README.md) 及 [build-logic](build-logic/) 管理。
- `public-plugin` 提供稳定的项目 DSL。仓库接入和环境检查由 `repository-conventions` 维护。两套重定向分别由 `native-bridge` 和独立的 `harmony-bridge` 管理。工件清单、源码接线、依赖替换和发布元数据由构建工具生成。
- Settings 统一读取 `local.properties` 的 `rachel.native.compose` 和 `rachel.harmony`，控制环境检查、隔离构建和 `nativeCompose { ... }`、`harmony { ... }` 下的模块加载。桥插件按开关和模块意图处理依赖。验收覆盖关闭桥接时的常规 JVM、Android、iOS 与独立 Native 目标。
- 消费模块通过 `nativeDesktopTarget = true` 或 `harmonyTarget = true` 选择目标，并在 `commonMain` 声明上游坐标。鸿蒙目标由隔离的补丁 KGP 注册，源码使用 `harmonyMain`，系统接口从 `platform.harmony.*` 引入。`ylcs-app/harmony-app` 通过 `feature` 消费 `ylcs-module:core`。

### 模块直接引用上游源码

在启用 Rachel 仓库约定的模块中，用 `upstreamSource("sdl")` 取得由根版本目录选定并准备好的 SDL3 源码。原始归档缓存在 `vendor/upstream/`，Picker 和 Native Compose 使用同一个 `vendor/native-compose/g/<hash>/sdl/source`。以后接入其他上游源码时，在构建逻辑中集中登记同步配方，消费模块仍通过同一个 DSL 按名称获取。

```kotlin
import love.yinlin.gradle.upstreamSource

rachel {
    multiplatform {
        interop {
            val sdl = upstreamSource("sdl")
            desktop { cpp(sdl) }
            native {
                cpp("sdl3") {
                    dependencyFiles = files()
                    includeDirs(sdl.dir("include").asFile)
                }
            }
        }
    }
}
```

Gradle Sync 在配置声明了上游源码的模块时准备目录，开启 Native Compose 时复用 Settings 已准备好的工作区，关闭时按需同步 SDL3。桌面 JNI 的 CMake 任务跟踪源码目录，通过 `RACHEL_CPP_SOURCE_DIRS` 传入源码位置，并在实际构建时编译 SDL3。Picker 的 Kotlin/Native cinterop 使用同一份头文件，链接由现有的 Skiko 依赖提供。

## Maven 发布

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

Maven 探针使用独立仓库和解析配置，明确区分项目替换与 Maven 工件。Native Compose Maintenance 和 OpenHarmony Maintenance 负责上游同步、依赖构建、桥接和这四个工程。产物完整性由发布清单检查。渲染、触摸和系统交互由对应应用工作流验收，重复的 HAP 和 UI 探针在应用工作流覆盖后收敛。

发布工作流还用独立的 `global-consumer:verifyReleaseKar` 编译真实 Compose Material API。该工程从已验证的完整 Maven 仓库解析 Gradle Module Metadata，检查桥插件选中的发布坐标、目标变体及提取出的 KLIB。签名上传在这项验收通过后执行。

## 实施顺序

1. 两套移植分别完成一个最小 KAR 发布与独立消费闭环。分别确认桌面完整三目标归档，以及包含 Apple 和鸿蒙 cinterop 的业务库如何完成多宿主归档。
2. 先迁一个横跨桌面和鸿蒙的适配工件，验收 IDEA、补丁和 Dokka，然后迁移其余维护源码。
3. 接通 `harmonyTarget` 和四个验证工程，验证真实框架依赖链、两个开关以及混合平台依赖解析，并收敛两条维护工作流。
4. 切换正式 Maven 坐标、版本、归档、签名及文档发布。在完整本地仓库独立消费通过后开放远端发布。

每阶段先完成约定范围内的实现和静态审查，再集中进行该阶段的编译、构建及测试。

## 第一阶段准备与验收

先使用本机 Windows x64 对应的 `mingwX64` 和补丁工具链的 `ohosArm64`。两边各准备一个最小生产者和一个独立消费方，发布目标为生成目录下的新建本地仓库。可以用 `org.example.karprobe:probe` 作为探针的上游坐标，由桥插件映射到 `love.yinlin.adaptation.<平台>.org.example.karprobe:probe`。生产者只声明本次验证的目标并生成 KAR。消费方通过桥插件请求原坐标，从本地 Maven 解析目标变体。首阶段以以下结果为准。

1. 桌面和鸿蒙均生成 `.kar.xz` 和指向该工件的 Gradle Module Metadata。消费方的命中组件是实际 Maven 模块。
2. 选中的平台分别是 `mingw_x64` 和 `ohos_arm64`。用最小公共接口验证 `expect/actual`。鸿蒙生产者自己的 cinterop 可在归档内找到，消费方可以链接调用它。
3. 检查上游请求、映射后坐标、解析到的文件和目标属性。两套桥都要分别验证本地项目替换和独立的 Maven 发布消费。
4. 用不含源码 composite 替换的消费工程验证。以正确的目标和源码附件导入 IDEA，并检查可定位到生产者的公共源码。IDE 检查与发布、编译结果分别记录。
5. 单目标验证结果与完整三目标、多宿主发布结果分别记录。后两项需要在各自工件完整时验收。

上述准备以当前版本目录、现有桌面桥和已准备的鸿蒙工具链为起点。首个闭环使用独立的验证目录和临时 Maven 仓库。完整发布验收通过后才切换正式发布入口。

### 本地运行 KAR 探针

探针由 [build-logic/verification/kar](build-logic/verification/kar/) 编排，平台源码位于各自的 `verification/`。每次选择一个新的运行标识。生产者和消费方分别启动 Gradle，消费侧只包含 `local-producer`、`global-consumer` 和 `dokka-producer`。本地仓库和构建结果位于 `vendor/kar-verification/<运行标识>/<平台>/`。

```powershell
$karRun = Get-Date -Format 'yyyyMMdd-HHmmss'
foreach ($platform in 'native', 'harmony') {
    .\gradlew.bat -p build-logic/verification/kar "-Pkar.run=$karRun" "-Pkar.platform=$platform" "-Pkar.role=producer" :maven-producer:stageKarProbe
    if ($LASTEXITCODE -ne 0) { throw "KAR publication failed on $platform" }
    .\gradlew.bat -p build-logic/verification/kar "-Pkar.run=$karRun" "-Pkar.platform=$platform" "-Pkar.role=consumer" :global-consumer:verifyKar :dokka-producer:verifyDokka
    if ($LASTEXITCODE -ne 0) { throw "KAR consumption failed on $platform" }
}
```

桌面探针运行当前宿主的可执行文件，鸿蒙探针链接 ARM64 共享库。两边都检查独立 Maven 组件、目标变体、归档引用、KGP 提取的 KLIB 和 IDE 依赖报告。鸿蒙还检查生产者的 POSIX cinterop KLIB。

构建和发行验证结果记在本地 `vendor/PROCESS.md`。对需要多个宿主的工件，按同一个版本输入收集各宿主的 KLIB、cinterop 和资源，再组装唯一的根归档及变体元数据。最终验收覆盖缺目标、重复变体和版本输入不一致时拒绝发布。
