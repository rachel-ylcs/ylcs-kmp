# Rachel OpenHarmony

本目录维护 Rachel 的鸿蒙 Kotlin/Native 移植。当前只维护 `ohosArm64`，编译器目标为 `ohos_arm64`，HAP ABI 为 `arm64-v8a`。

各模块的状态、验证结果和未接入项见 [移植进度表](PROGRESS.md)。

## 源码边界

- `adaptation/<上游 group>_<artifact>/` 保存 Rachel 维护的工件配置和 `harmonyMain` 适配。平台工件提供 `platform.harmony.posix`、`platform.harmony.ability` 和 `platform.harmony.time`。I/O 通过 AbilityKit 获取应用临时目录。日期库从 TimeService 读取当前时区，按鸿蒙 `tzdata` 的 48 字节索引定位时区数据，再复用上游的 TZif 解析器。
- `upstream/patches/` 保存上游差异，包括 Kotlin 编译目标、SDK、stdlib 和 runtime，AtomicFU 和 I/O 的 POSIX 绑定，协程的 Kotlin 2.5 兼容，以及日期库的系统时区数据库接入。
- `verification/runtime/` 是验证 Worker 调度、异常捕获和显式 GC 的独立 KMP 库。`verification/application/` 从 `harmonyMain` 消费移植工件和平台绑定，构建供 HAP 调用的 Kotlin 共享库。`verification/hap/` 保存 N-API 入口和 ArkTS 宿主源码。
- 根目录的 `vendor/upstream/` 保存共享的 Git 检出、发行归档、AndroidX 源码 JAR 和 Skia 源码。`vendor/open-harmony/` 保存鸿蒙的补丁工作区、SDK、工具缓存和 QEMU 镜像。`open-harmony/build/` 保存 KLIB、HAP、签名材料和验证输出。
- 鸿蒙和桌面共用 Skiko 发布归档以及 Compose Multiplatform Core 的 Git 检出。鸿蒙准备任务分别在 `vendor/open-harmony/skiko-sources/` 和 `vendor/open-harmony/compose-ui-sources/` 应用平台补丁。Skia 版本由 Skiko 声明的 tag 决定，第三方依赖来自该 Skia 提交的 `DEPS`。
- `build-logic/repository-conventions` 的 `openharmony` 包维护 SDK 探测、安装、工具链构建和打包任务，供根工程和鸿蒙专用 Gradle 入口使用。

## 准备工具链与 IDEA

Windows x64 和 Linux x64 使用同一套 Gradle 任务。根 Gradle Wrapper 使用 JDK 25。上游 Kotlin 首次构建时使用 JDK 21 和 JDK 17 工具链，Gradle 找不到 JDK 17 时可通过 `-Pharmony.jdk17=<路径>` 指定已安装的版本。Linux 需要 Git、tar 和 unzip。

可在根目录的 `local.properties` 指定已有的 DevEco Studio 或 OpenHarmony SDK。Windows 路径可使用正斜杠。

```properties
rachel.harmony=true
harmony.sdk.dir=C:/Tools/DevEco Studio/sdk
```

Windows x64 和 Linux x64 的根构建默认启用鸿蒙，包括 GitHub Actions。将 `rachel.harmony` 设为 `false` 可关闭。启用时，根工程的环境检查会探测 SDK，缺少 SDK 时输出提示并继续配置。鸿蒙专用 Gradle 工程会使用探测到的 SDK，或由准备任务自动安装。也可通过 `OHOS_NATIVE_SDK`、`DEVECO_SDK_HOME` 或 `-Pharmony.sdk.dir` 指定 SDK。

```powershell
./gradlew.bat -p open-harmony prepareVerification
```

```bash
bash ./gradlew -p open-harmony prepareVerification
```

缺少 SDK 时，`prepareVerification` 依赖 `installNativeSdk`，后者按 `upstream/sdk.properties` 下载并校验官方压缩包，只安装当前宿主的 Native、ArkTS、JS 和工具链组件。也可单独运行 `installNativeSdk`，或用 `-Pharmony.sdk.archive=<文件>` 复用同一官方压缩包。

准备任务按根 `libs.versions.toml` 选择 Kotlin 标签和当前宿主的同版本官方 Kotlin/Native 发行包，在 `vendor/open-harmony/g/<hash>/` 中为宿主、Kotlin 版本和补丁隔离工作区，重建 stdlib、OHOS runtime 和平台 KLIB。任务还会按版本目录同步 Kotlinx 和 Ktor 的发行标签，以及 Google Maven 发布的 AndroidX Native 源码 JAR。所有移植产物都由 `ohosArm64` 编译。可用 `-Pharmony.officialNative` 指定已有的同版本发行包，或用 `--offline` 复用已缓存的输入。

根工程同步和 `prepareVerification` 都会输出一份上游同步报告，依次列出 `Native-Compose` 和 `Open-Harmony` 的启用状态、根版本目录的 `kotlin`、`cmp`、`skiko`、`sdl`、`icu`，以及两套移植各自的中间目录。尚未准备好的目录标记为 `pending`。首次下载后，Git 缓存按仓库复用目录，已校验的归档按工件复用。同一个根版本目录的改动对两套移植同时生效。

Ktor CIO 使用根版本目录选定的 Mbed TLS。准备任务校验发行源码的 SHA-256，使用鸿蒙 SDK 随附的 Clang、CMake 和 Ninja 构建 ARM64 静态库，并通过 `platform.harmony.tls` 链入 Kotlin/Native。TLS 默认读取 OpenHarmony 系统根证书并验证主机名。私有 CA 可通过鸿蒙的 `https { trustedCertificatesPem = pem }` 配置。

鸿蒙 `Dispatchers.Main` 由 `kotlinx-coroutines-core` 提供。原生宿主在主线程的 Node-API 模块初始化时，把 `napi_env` 交给 `initializeHarmonyMainDispatcher`，调度器通过 `platform.harmony.napi` 接到应用主事件循环。验证 HAP 的原生入口已接入该初始化。Kotlin 调用方直接使用 `Dispatchers.Main` 或 `Dispatchers.Main.immediate`。

渲染前的 Compose Runtime、Saveable、Retain 和 AndroidX 集成来自对应版本的 AndroidX Native 源码 JAR。独立验证工程将 CMP 的 Runtime 和 Saveable 坐标指向同一份 `ohosArm64` 实现，Compose 编译插件与根版本目录的 Kotlin 版本一致。HAP 探针使用内存节点树和帧时钟执行重组、状态恢复和导航。

`buildSkiko` 使用本机 Python 3、Skia 上游指定的 GN，以及鸿蒙 SDK 的 Clang 和 Ninja。启用 `rachel.harmony` 时，环境检查从 PATH 选择可运行的 Python 3，也可通过根 `local.properties` 的 `harmony.python` 或 `-Pharmony.python=<可执行文件>` 指定。本仓库没有固定 Python 小版本，当前使用 3.13.5 验证。Gradle 将 ARM64 Skia 和 Skiko C++ 绑定装入 cinterop 工件。绘制层接收 ArkUI XComponent 的原生窗口，默认尝试 Vulkan，失败后尝试 EGL/OpenGL ES，EGL 初始化失败时还可使用软件光栅。Vulkan 的 swapchain 实现与 Native Desktop 共用源码，鸿蒙适配通过 `VK_OHOS_surface` 接入。

`prepareComposeUi` 从根版本目录选定的 CMP 标签准备八个 UI 工件。验证模块通过 `org.jetbrains.compose.ui:ui` 消费 OHOS 变体。Compose 场景使用现有 Skiko 绘制层和主线程调度器。XComponent 的窗口生命周期、显示密度与触摸事件通过 `platform.harmony.ui` 接入，ArkTS 声明页面容器。

首次准备完成后，在 IDEA 重新加载根 Gradle 工程。根工程会导入 `harmony-verification` 的 `runtime`、`application` 和移植库模块，它们都有真实的 `ohosArm64` 目标和 `harmonyMain`。准备任务会将选定的 SDK 路径写入本机 Kotlin/Native 发行版，IDEA 同步时 cinterop 会读取该路径。更换 SDK 后重新执行 `prepareVerification`。验证工程使用独立的 KGP 类路径，并通过当前 Kotlin 版本的内部 preset 注册接口接入 OHOS。移植库的依赖替换作用于此验证工程。

## App SDK 版本

根 `repository { rachel { harmony { ... } } }` 和独立鸿蒙构建加载同一份 [SDK 配置](gradle/sdk.settings.gradle.kts)。当前 `compileSdk` 和 `targetSdk` 为 API 26，`minSdk` 为 API 23。准备工具链时校验已选 Native SDK 的 API，打包时校验 `minSdk ≤ targetSdk ≤ compileSdk`，并把版本写到项目级 `build-profile.json5`。验证 HAP 当前在 API 26 QEMU 上运行。API 23 是声明的兼容下限，仍待该版本设备的运行验证。

## Ability 入口

应用在自己的 ArkTS 工程中显式编写 `EntryAbility.ets`，继承框架的 `ComposeAbility`，再通过 `module.json5` 的 `abilities[].srcEntry` 指向它。验证工程在打包时将共享基类放入 `entry/src/main/ets/rachel/`，入口文件由验证应用自己维护。

```typescript
import { ComposeAbility } from '../rachel/ComposeAbility';

export default class EntryAbility extends ComposeAbility {
}
```

基类默认加载 `pages/Index`，可以覆盖 `getContentPage()` 指定其他页面。基类通过传给页面的 `LocalStorage` 暴露 Ability 前后台状态。验证页使用 `@Entry({ useSharedStorage: true })` 接收这个状态并交给 Kotlin Compose 场景。自定义页面同样可以调用 Kotlin 宿主的 `setContent`。额外 Ability 可在同一个清单中各自声明。

## ARM64 HAP 与模拟器

```powershell
./gradlew.bat -p open-harmony verifyArm64Link
./gradlew.bat -p open-harmony assembleHap
```

Gradle 构建验证模块并检查 ELF 架构、Kotlin 导出符号和 `getpid` 系统依赖。Hvigor 和 ohpm 将共享库、N-API 入口和 SDK 的 `libc++_shared.so` 打入 HAP。Windows 可复用 DevEco Studio 随附的工具，两种宿主都可用 `-Pharmony.commandLineTools=<解压后的 command-line-tools 目录>` 或 `DEVECO_COMMAND_LINE_TOOLS_HOME` 指定官方 DevEco 命令行工具。Linux 上将上述命令的 `./gradlew.bat` 换成 `bash ./gradlew`。生成的工程和 HAP 位于 `open-harmony/build/hap/`。

GitHub Actions 的 [OpenHarmony Maintenance](../.github/workflows/open-harmony.yml) 在 Linux x64 上安装公开 SDK，运行 `verifyNativeSdk` 和 `verifyArm64Link`。两个任务覆盖 SDK C 编译和链接、移植工具链准备、cinterop、基础库验证模块以及 ARM64 ELF 检查。

当前 `ohosArm64` 目标由验证工程使用。后续业务模块应用鸿蒙桥插件后，模块的常规 `build` 将编译其 `ohosArm64` 目标，并通过插件的任务依赖复用鸿蒙工具链准备。

Windows x64 可以在 WSL 中用 QEMU 的 TCG 模式启动 [OpenHarmony ARM64 镜像](https://github.com/harmony-contrib/ohos-qemu/releases/tag/v20261117)。可以在根目录的 `vendor/open-harmony/` 解压镜像。在解压后的 `arm64_virt-phone` 目录运行 `bash launch/linux.sh --headless --accel tcg --audio none --hdc-port 15555`，等待系统和 HDC 启动。已验证的客体是 OpenHarmony 7.0.0.39，API 26。

```powershell
$hdc = 'C:/Tools/DevEco Studio/sdk/default/openharmony/toolchains/hdc.exe'
& $hdc tconn 127.0.0.1:15555
./gradlew.bat -p open-harmony verifyEmulator '-Pharmony.target=127.0.0.1:15555'
```

`verifyEmulator` 签名、安装并启动 HAP。Kotlin 探针覆盖 Runtime、Kotlinx、AndroidX 和 Ktor 客户端。Ktor CIO 在模拟器内验证 HTTP/1.1 回环请求、压缩 JSON 响应、SSE 事件读取和 `ws://` 消息往返。gzip 和 deflate 通过 `platform.harmony.zlib` 调用系统 `libz.so`。

Gradle 用当前 JDK 生成测试 CA 和 `localhost` 证书，在宿主回环地址启动 TLS 验证对端，并通过 HDC 将模拟器的 `17891` 端口临时转发给它。探针验证 HTTPS、WSS 正常关闭，以及不可信 CA 和主机名不匹配的拒绝行为。测试私钥保存在本机忽略目录，HAP 只包含测试 CA 公钥证书。Gradle 在验证结束后移除转发。

探针检查 `Main` 和 `Main.immediate` 回到应用主线程后的排队、延时恢复和取消，并在主线程运行 Compose Runtime 和 AndroidX 集成探针。Skiko 探针核对离屏像素、系统字体和中英文段落排版，还会在 XComponent 用显式 OpenGL 后端提交一帧。Compose UI 探针使用默认后端，核对 Ability 前台信号和首帧像素，向 XComponent 注入触摸后核对更新帧。日志包含实际后端以及适用的 Vulkan 回退原因。各工件的验证范围见 [移植进度表](PROGRESS.md)。

## 升级上游

更新根版本目录后运行同一 Gradle 任务。Kotlin 工作区按版本和补丁内容隔离，移植库源码按各自的版本隔离。补丁或源集上下文变化时，修订 `upstream/patches/` 中对应的补丁或工件的 `adaptation/` 配置即可重跑。

已有 checkout 可以把原来的 `open-harmony/vendor/` 移到根目录的 `vendor/open-harmony/` 后再执行准备任务。若已存在 Kotlin Git worktree，移动后从新的上游检出运行 `git worktree repair <各工作区的 source 目录>`。系统安装的 DevEco Studio 和自定义 SDK 路径沿用本地配置。

## 工具链单独验证

```powershell
./gradlew.bat -p open-harmony verifyNativeSdk
./gradlew.bat -p open-harmony buildWindowsBaseline
```

`verifyNativeSdk` 使用 SDK 的 Clang 和 sysroot 链接 ARM64 C 探针。可用 `-Pharmony.kotlinClang` 指定 Kotlin 配套的 Clang，额外验证由它生成的 LLVM bitcode 和 AArch64 对象，再用配套 LLD 链接。

`buildWindowsBaseline` 用于从源码重建完整的上游 Windows 发行包，产物位于 `vendor/open-harmony/baseline-<version>/kotlin-native/dist/`。此任务会编译宿主 JNI 库，需要 MSVC 和 Windows SDK。可通过 `-Pharmony.jdk17` 传入 JDK 17 路径。日常 `prepareToolchain` 复用同版本发行包中的官方宿主库，并逐一核对 SHA-256。

使用 Kotlin 配套的 Clang 编译 OHOS C++ 时，C++ 头文件和运行库应来自同一套 OHOS SDK。当前验证过的 SDK 使用 `native/llvm/include/libcxx-ohos/include/c++/v1`，可用 `-nostdinc++ -isystem <目录>` 选中这套头文件。链接沿用 SDK 的 OHOS libc++ 配置。
