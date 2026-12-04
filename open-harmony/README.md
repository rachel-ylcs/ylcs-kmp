# Rachel OpenHarmony

本目录维护 Rachel 的鸿蒙 Kotlin/Native 移植。当前只维护 `ohosArm64`，编译器目标为 `ohos_arm64`，HAP ABI 为 `arm64-v8a`。

本地移植进度表位于 `vendor/PROCESS.md`，和本机验证记录一起由 Git 忽略。

## 源码边界

- `adaptation/<上游 group>_<artifact>/` 保存 Rachel 维护的工件配置和 `harmonyMain` 适配。平台工件提供 `platform.harmony.posix`、`platform.harmony.ability` 和 `platform.harmony.time`。I/O 通过 AbilityKit 获取应用临时目录。日期库从 TimeService 读取当前时区，按鸿蒙 `tzdata` 的 48 字节索引定位时区数据，再复用上游的 TZif 解析器。
- `upstream/patches/` 保存上游差异，包括 Kotlin 编译目标、SDK、stdlib 和 runtime，AtomicFU 和 I/O 的 POSIX 绑定，协程的 Kotlin 2.5 兼容，以及日期库的系统时区数据库接入。
- `verification/runtime/` 是验证 Worker 调度、异常捕获和显式 GC 的独立 KMP 库。`verification/application/` 从 `harmonyMain` 消费移植工件和平台绑定，构建供 HAP 调用的 Kotlin 共享库。`verification/hap/` 保存 N-API 入口和 ArkTS 宿主源码。
- 根目录的 `vendor/upstream/` 保存共享的 Git 检出、发行归档、AndroidX 源码 JAR 和 Skia 源码。`vendor/open-harmony/` 保存鸿蒙的补丁工作区、SDK、工具缓存和 QEMU 镜像。`open-harmony/build/` 保存 KLIB、HAP、签名材料和验证输出。
- 鸿蒙和桌面共用 Skiko 发布归档与 Compose Multiplatform Core 的 Git 检出。两边用到的同一 Material 工件也共用 Maven 源码归档。鸿蒙准备任务在 `vendor/open-harmony/` 下生成平台工作区。Skia 版本由 Skiko 声明的 tag 决定，第三方依赖来自该 Skia 提交的 `DEPS`。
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

根工程同步和 `prepareVerification` 都会输出一份上游同步报告，依次列出 `Native-Compose` 和 `Open-Harmony` 的启用状态、根版本目录的 `kotlin`、`cmp`、`material3-adaptive`、`navigation3`、`skiko`、`sdl`、`icu`，以及两套移植各自的中间目录。尚未准备好的目录标记为 `pending`。首次下载后，Git 缓存按仓库复用目录，已校验的归档按工件复用。同一个根版本目录的改动对两套移植同时生效。

Ktor CIO 使用根版本目录选定的 Mbed TLS。准备任务校验发行源码的 SHA-256，使用鸿蒙 SDK 随附的 Clang、CMake 和 Ninja 构建 ARM64 静态库，并通过 `platform.harmony.tls` 链入 Kotlin/Native。TLS 默认读取 OpenHarmony 系统根证书并验证主机名。私有 CA 可通过鸿蒙的 `https { trustedCertificatesPem = pem }` 配置。

鸿蒙 `Dispatchers.Main` 由 `kotlinx-coroutines-core` 提供。原生宿主在主线程的 Node-API 模块初始化时，把 `napi_env` 交给 `initializeHarmonyMainDispatcher`，调度器通过 `platform.harmony.napi` 接到应用主事件循环。验证 HAP 的原生入口已接入该初始化。Kotlin 调用方直接使用 `Dispatchers.Main` 或 `Dispatchers.Main.immediate`。

渲染前的 Compose Runtime、Saveable、Retain 和 AndroidX 集成来自对应版本的 AndroidX Native 源码 JAR。独立验证工程将 CMP 的 Runtime 和 Saveable 坐标指向同一份 `ohosArm64` 实现，Compose 编译插件与根版本目录的 Kotlin 版本一致。HAP 探针使用内存节点树和帧时钟执行重组、状态恢复和导航。

`buildSkiko` 使用本机 Python 3、Skia 上游指定的 GN，以及鸿蒙 SDK 的 Clang 和 Ninja。启用 `rachel.harmony` 时，环境检查从 PATH 选择可运行的 Python 3，也可通过根 `local.properties` 的 `harmony.python` 或 `-Pharmony.python=<可执行文件>` 指定。本仓库没有固定 Python 小版本，当前使用 3.13.5 验证。Gradle 将 ARM64 Skia 和 Skiko C++ 绑定装入 cinterop 工件。绘制层接收 ArkUI XComponent 的原生窗口，默认尝试 Vulkan，失败后尝试 EGL/OpenGL ES，EGL 初始化失败时还可使用软件光栅。Vulkan 的 swapchain 实现与 Native Desktop 共用源码，鸿蒙适配通过 `VK_OHOS_surface` 接入。

`prepareComposeUi` 从根版本目录选定的 CMP 标签准备 Compose UI、Foundation Layout、Animation Core、Animation、Animation Graphics 和 Foundation 工件。`prepareComposeMaterialSources` 使用相同的 `cmp` 版本，准备 Material、Material 3 和各自的 Ripple 发布源码。验证模块通过普通 Maven 坐标消费这些工件的 `ohosArm64` 变体。Material 3 的日历格式、数字、周起始日和日期输入使用随 Skia 静态链接的 ICU。Animation Graphics 复用 Compose 的矢量 painter，Android drawable XML 加载仍由 Android 平台源集提供。

`prepareComposeMaterialSources` 同时准备 Window Size Class 和 Adaptive Navigation Suite，两者跟随 `cmp`。Adaptive、Adaptive Layout、Adaptive Navigation 和 Adaptive Navigation 3 跟随 `material3-adaptive`，Navigation 3 UI 跟随 `navigation3`。窗口大小和密度来自 XComponent 的 Compose `LocalWindowInfo`，设备姿态沿用上游非 Android 源集的默认值。

`prepareComposeResources` 按同一 `cmp` 版本从共享的 Compose Multiplatform 检出准备 `components-resources`。Compose Gradle 插件照常生成 `Res` 访问器，`prepareHarmonyHapResources` 汇集 `ohosArm64` 资源，打包任务将其复制到 HAP 的 `resources/rawfile/composeResources/` 并校验文件内容。Ability 将系统 `ResourceManager` 对象交给 Kotlin/Native 初始化，其后由 `platform.harmony.resources` 通过 Native Rawfile API 完成读取。

Kotlin 调用方使用常规的 `Res.readBytes`、`stringResource`、`painterResource` 和 `Font`。鸿蒙的 `Res.getUri` 返回 `resource://rawfile/` URI，可用于支持该协议的宿主组件。语言和密度沿用当前窗口与平台提供的信息，主题跟随现有 Compose/Skiko 系统主题状态。

API 26 ARM64 HAP 探针通过生成的 `Res` 读取 UTF-8 文件和字符串表，并在 Vulkan 场景显示位图、矢量与字体。截图中的左侧卡片显示随 HAP 打包的资源。

Compose 场景使用现有 Skiko 绘制层和主线程调度器。XComponent 的窗口生命周期、显示密度与触摸事件通过 `platform.harmony.ui` 接入，ArkTS 声明页面容器。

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

宿主页面的 `onBackPress()` 将返回事件交给 `HarmonyComposeScene.dispatchSystemBack()`，再把处理结果交回 ArkUI。场景提供根 `NavigationEventDispatcher`，由 Compose `BackHandler` 和 Navigation 3 等调用方按上游规则注册。场景未消费时，ArkUI 继续执行页面的默认返回行为。

`ComposeAbility` 把窗口 ID 和避让变化信号放入共享 `LocalStorage`。页面用 XComponent 在窗口中的像素偏移更新场景。Compose 通过 `platform.harmony.window` 查询原生窗口的系统栏、导航指示条、屏幕挖孔、手势区和键盘避让区，将与 XComponent 边缘相交的部分提供给 `WindowInsets`。应用可继续使用 `WindowInsets.systemBars`、`navigationBarsPadding()` 等公共 API。

`ComposeAbility.onConfigurationUpdate()` 通过共享 `LocalStorage` 通知宿主页面。宿主在初始化时及收到通知后，将 Ability 的 `ResourceManager` 交给 Skiko 的 `refreshHarmonySystemTheme()`。Kotlin/Native 通过 `platform.harmony.resources` 读取颜色模式，Compose 场景据此更新 `isSystemInDarkTheme()` 和 Compose Resources 的深浅色资源选择。应用可在自己的 `EntryAbility` 中调用 `setColorMode(COLOR_MODE_NOT_SET)`，让应用颜色模式跟随设备外观。

Compose 的 `LocalClipboard` 通过 `platform.harmony.pasteboard` 读写系统纯文本剪贴板，`LocalClipboardManager` 也使用同一系统剪贴板。文本选择菜单查询数据类型，实际粘贴时才读取内容。`LocalClipboard` 在 I/O 调度器执行读写。宿主可在系统 `PasteButton` 返回授权成功后发起 Compose 粘贴，自定义入口则遵循应用的系统读取权限。

Compose 文本框通过 `platform.harmony.inputmethod` 接入系统输入法。`HarmonyComposeScene` 在前台窗口为获得焦点的编辑器注册原生回调，并在编辑会话结束、窗口进入后台或场景销毁时释放绑定。使用 `TextFieldState` 的输入框和旧版 `TextFieldValue` 输入框共用这一入口。页面可以在宿主设置 `KeyboardAvoidMode.NONE`，让 XComponent 保持原尺寸，再由 Compose 的 `WindowInsets.ime` 和 `imePadding()` 处理键盘遮挡。宿主页将系统返回交给场景后，场景优先收起当前编辑器的键盘。

支持预编辑的输入法可更新 Compose 的组合文本，替换整个组合区或其中一段，并在结束预编辑时保留文字、清除组合标记。预编辑区间使用 SDK 的 UTF-16 坐标。超出范围或切分代理对的请求会被拒绝，密码输入框保持关闭预编辑。

使用原生 XComponent 的宿主可通过 `HarmonyComposeScene.bindHardwareKeyboard()` 绑定可获得焦点的组件。回调在 Kotlin/Native 中把按下、抬起和修饰键转换为 Compose `KeyEvent`，并返回场景的消费结果。字符输入继续由系统输入法提交。方向键、选区操作和快捷键通过上游 Compose 的焦点及文本编辑逻辑处理，当前编辑器再把新的选区同步给系统输入法。

## ARM64 HAP 与模拟器

```powershell
./gradlew.bat -p open-harmony verifyArm64Link
./gradlew.bat -p open-harmony assembleHap
```

Gradle 构建验证模块并检查 ELF 架构、Kotlin 导出符号和 `getpid` 系统依赖。Hvigor 和 ohpm 将共享库、N-API 入口和 SDK 的 `libc++_shared.so` 打入 HAP。Windows 可复用 DevEco Studio 随附的工具，两种宿主都可用 `-Pharmony.commandLineTools=<解压后的 command-line-tools 目录>` 或 `DEVECO_COMMAND_LINE_TOOLS_HOME` 指定官方 DevEco 命令行工具。Linux 上将上述命令的 `./gradlew.bat` 换成 `bash ./gradlew`。生成的工程和 HAP 位于 `open-harmony/build/hap/`。

GitHub Actions 的 [OpenHarmony Maintenance](../.github/workflows/open-harmony.yml) 在 Linux x64 上分别准备 SDK、Kotlin/Native 发行包和 Compose 构建输入，再用单个 Gradle worker 链接调试版 ARM64 探针。验证工程为链接进程配置独立的 3 GiB JVM 堆。SDK 和修补后的发行包在各自准备成功时保存缓存，链接失败时仍可在后续运行中复用。

`prepareLinkVerification` 准备当前 Compose 探针用到的绑定和源码。`prepareVerification` 用于本地完整导入，还会准备 Ktor 和 TLS。`verifyArm64Link` 检查当前探针导出的符号、架构和系统动态依赖。模拟器上的 UI 和输入交互通过 `verifyEmulator` 验证。

### 构建鸿蒙应用模块

[`ylcs-app/harmony-app`](../ylcs-app/harmony-app/) 当前承载测试应用的 Kotlin、ArkTS 和 HAP 清单，后续可沿用该模块接入业务。根设置通过 `harmony { module("harmony-app") }` 接入该模块。模块任务在独立 Gradle 进程运行 [`verification`](verification/) 中的鸿蒙构建，并复用本目录准备的工具链和移植源码。

应用依赖模块目录下的普通 KMP 库 `feature`。库在 `commonMain` 声明上游 Coroutines 坐标，通过 `love.yinlin.harmony-bridge` 添加 `ohosArm64` 和 `harmonyMain`。鸿蒙目标解析本地移植工程，JVM 继续使用上游 Maven 工件。应用显式声明的 ArkTS `EntryAbility` 继承 `ComposeAbility`，将窗口生命周期传给 XComponent，由 Kotlin 调用 `HarmonyComposeScene.setContent`。Compose 根布局使用 `safeDrawingPadding()` 避让系统栏和挖孔。

独立构建中的应用脚本使用 `love.yinlin.harmony-application`，由它应用鸿蒙桥插件并接上 Kotlin/Native DSL 声明的 Debug 共享库。应用通过 `harmonyApplication.napiModule` 指定 N-API 模块名。插件从应用目录的 `hap/` 读取 ArkTS 工程，从 `hap/entry/src/main/cpp/<napiModule>.c` 编译 N-API 入口，并使用链接任务生成的头文件和共享库。

```powershell
./gradlew.bat :ylcs-app:harmony-app:assembleHarmonyHap
./gradlew.bat :ylcs-app:harmony-app:verifyHarmonyHap '-Pharmony.target=127.0.0.1:15555'
```

`assembleHarmonyHap` 检查两套依赖图、编译 JVM 及 OpenHarmony 目标并生成 `open-harmony/build/verification/harmony-app/hap/harmony-app-unsigned.hap`。`verifyHarmonyHap` 在模拟器安装并启动 HAP，核对 Kotlin cinterop 的 PID，点击 Compose 按钮并等待计数从 0 变为 1 后截图。

在根目录 `local.properties` 设置 `rachel.harmony=false` 后，主仓库不加载 `harmony-app`，测试库保留 JVM 目标。此时可以用 `./gradlew.bat -p open-harmony/verification :harmony-app-feature:compileKotlinJvm` 构建该库。首次在 IDE 中导入鸿蒙 Kotlin 源集，可先执行 `./gradlew.bat -p open-harmony prepareLinkVerification`，然后打开 `open-harmony/verification`。

Windows x64 可以在 WSL 中用 QEMU 的 TCG 模式启动 [OpenHarmony ARM64 镜像](https://github.com/harmony-contrib/ohos-qemu/releases/tag/v20261117)。可以在根目录的 `vendor/open-harmony/` 解压镜像。在解压后的 `arm64_virt-phone` 目录运行 `bash launch/linux.sh --headless --accel tcg --audio none --hdc-port 15555`，等待系统和 HDC 启动。已验证的客体是 OpenHarmony 7.0.0.39，API 26。

```powershell
$hdc = 'C:/Tools/DevEco Studio/sdk/default/openharmony/toolchains/hdc.exe'
& $hdc tconn 127.0.0.1:15555
./gradlew.bat -p open-harmony verifyEmulator '-Pharmony.target=127.0.0.1:15555'
```

`verifyEmulator` 签名、安装并启动 HAP，用 Kotlin/Native 的 `getpid()` 和 ArkTS 的 `process.pid` 核对共享库加载。Skiko 探针核对离屏像素、系统字体和中英文段落排版，还会在 XComponent 用显式 OpenGL 后端提交一帧。Compose 场景核对首帧布局、Foundation 文本和两代 Material 的主题色。模拟器点击 Material 3 按钮，探针检查 `LazyColumn` 滚动后的可见项、`Animatable` 的中间帧、`AnimatedVisibility` 的最终像素和矢量沿路径移动后的像素。日期探针使用英语和阿拉伯语校验 Material 3 日期格式器。日志包含实际后端、验证结果以及适用的 Vulkan 回退原因。

Adaptive 探针读取实际 XComponent 的像素和 dp 尺寸，并在同一场景模拟 400 dp 和 900 dp 宽的窗口。它检查 Navigation Suite 从底部导航栏切到侧边导航轨、Adaptive Navigator 打开详情，以及 Navigation 3 列表详情场景从单窗格切到双窗格。

系统返回探针在 Navigation 3 详情打开后发出系统 Back 事件，检查 Compose 消费事件并呈现列表帧。它同时核对原生底部导航边距、`navigationBarsPadding()` 的布局和键盘收起时的 IME 边距。截图后再发出一次系统 Back，确认列表根路由将事件交还给 ArkUI。

主题探针通过验证页的 ArkUI 按钮切换应用颜色模式，在同一个 Kotlin 进程中检查 Compose 主题和 `values-dark` 资源随配置更新。验证任务在切换后的帧截图，随后恢复应用跟随系统，再验证列表根路由的系统返回行为。

剪贴板探针由同一次 Compose 点击准备测试文本，使用 `LocalClipboard` 写入包含中文和 emoji 的纯文本，核对新版和旧版接口的 `text/plain` 元数据。系统 `PasteButton` 授权后，探针读回文本并绘制到窗口。设备拒绝授权时，探针单独报告写入结果或保留原剪贴板内容。探针结束时检查剪贴板变更次数，仍为测试写入时恢复原内容。

输入法探针点击 Compose `BasicTextField` 并使用参考 QEMU 镜像默认的 800×500 显示和 Kika 键盘。Gradle 点击键盘输入 `hio`、退格得到 `hi`，检查 `imePadding()` 将标记移到键盘上方，并确认系统返回收起键盘后边距归零且文本保留。

硬件键盘探针向同一个文本框发送左方向键、Shift 加左方向键和 Ctrl+A，逐步核对光标和选区。随后用 Tab 切换到旧版 `TextFieldValue` 输入框，再用 Ctrl+A 选中文字，由系统键盘替换成 `h`，并核对两套编辑入口的键盘收起和页面返回行为。

`verifyEmulator` 在更新帧和场景检查通过后，通过 HDC 截取模拟器当前画面，将 PNG 保存到 `vendor/open-harmony/screenshots/`，并在控制台打印路径。每轮移植交付附上能展示本轮效果的模拟器截图。截图与进度表一同按根目录的 `vendor/` 规则忽略。

## 升级上游

更新根版本目录后运行同一 Gradle 任务。Kotlin 工作区按版本和补丁内容隔离，移植库源码按各自的版本隔离。补丁或源集上下文变化时，修订 `upstream/patches/` 中对应的补丁或工件的 `adaptation/` 配置即可重跑。

已有 checkout 可以把原来的 `open-harmony/vendor/` 移到根目录的 `vendor/open-harmony/` 后再执行准备任务。若已存在 Kotlin Git worktree，移动后从新的上游检出运行 `git worktree repair <各工作区的 source 目录>`。系统安装的 DevEco Studio 和自定义 SDK 路径沿用本地配置。

## 工具链单独验证

```powershell
./gradlew.bat -p open-harmony buildWindowsBaseline
```

`buildWindowsBaseline` 用于从源码重建完整的上游 Windows 发行包，产物位于 `vendor/open-harmony/baseline-<version>/kotlin-native/dist/`。此任务会编译宿主 JNI 库，需要 MSVC 和 Windows SDK。可通过 `-Pharmony.jdk17` 传入 JDK 17 路径。日常 `prepareToolchain` 复用同版本发行包中的官方宿主库，并逐一核对 SHA-256。

使用 Kotlin 配套的 Clang 编译 OHOS C++ 时，C++ 头文件和运行库应来自同一套 OHOS SDK。当前验证过的 SDK 使用 `native/llvm/include/libcxx-ohos/include/c++/v1`，可用 `-nostdinc++ -isystem <目录>` 选中这套头文件。链接沿用 SDK 的 OHOS libc++ 配置。
