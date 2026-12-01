# Rachel OpenHarmony

本目录维护 Rachel 的鸿蒙 Kotlin/Native 移植。当前只维护 `ohosArm64`，编译器目标为 `ohos_arm64`，HAP ABI 为 `arm64-v8a`。

## 源码边界

- `adaptation/<上游 group>_<artifact>/` 保存 Rachel 维护的工件配置和 `harmonyMain` 适配。平台工件提供 `platform.harmony.posix`、`platform.harmony.ability` 和 `platform.harmony.time`。I/O 通过 AbilityKit 获取应用临时目录。日期库从 TimeService 读取当前时区，按鸿蒙 `tzdata` 的 48 字节索引定位时区数据，再复用上游的 TZif 解析器。
- `upstream/patches/` 保存上游差异，包括 Kotlin 编译目标、SDK、stdlib 和 runtime，AtomicFU 和 I/O 的 POSIX 绑定，协程的 Kotlin 2.5 兼容，以及日期库的系统时区数据库接入。
- `verification/runtime/` 是验证 Worker 调度、异常捕获和显式 GC 的独立 KMP 库。`verification/application/` 从 `harmonyMain` 消费移植工件和平台绑定，构建供 HAP 调用的 Kotlin 共享库。`verification/hap/` 保存 N-API 入口和 ArkTS 宿主源码。
- `vendor/` 保存忽略的上游 checkout、编译器发行版、工具链和缓存。`build/` 保存忽略的 KLIB、HAP、签名材料和验证输出。仓库只维护可重建这些内容的源码、配置和补丁。

## 准备工具链与 IDEA

在根目录的 `local.properties` 配置 DevEco Studio SDK。Windows 路径可使用正斜杠。

```properties
rachel.harmony=true
harmony.sdk.dir=C:/Tools/DevEco Studio/sdk
```

`rachel.harmony` 默认开启。设为 `false` 时，根构建跳过鸿蒙 SDK 环境检查和验证工程的导入。也可用 `OHOS_NATIVE_SDK`、`DEVECO_SDK_HOME` 或 Gradle 参数 `-Pharmony.sdk.dir` 指定 SDK。当前构建宿主为 Windows x64，使用根 Gradle Wrapper、JDK 25 和 Git。工具链准备、打包和签名任务暂时还通过 `gradle/` 中的 PowerShell 7.4+ 辅助脚本调用外部工具。

```powershell
./gradlew.bat -p open-harmony prepareVerification
```

准备任务按根 `libs.versions.toml` 选择 Kotlin 标签和同版本的官方 Windows Native 发行包。独立发行包位于 `vendor/ohos-<version>-<patchHash>/dist/`，包含重新构建的 stdlib、OHOS runtime 和平台 KLIB。官方宿主 DLL 会逐一核对 SHA-256。任务还会按版本目录选择 AtomicFU、协程、I/O、序列化和日期库的 Git 标签，在 `vendor/kotlinx-sources/` 准备源码。验证应用使用标准版本目录依赖，由工程解析到本地 OHOS 工件。协程和序列化加载 Kotlin 同版本的编译器插件。可用 `-Pharmony.officialNative` 指定已有的同版本发行包，`--offline` 复用已准备的上游输入和 Gradle 依赖。

首次准备完成后，在 IDEA 重新加载根 Gradle 工程。根工程会导入 `harmony-verification` 的 `runtime`、`application` 和移植库模块，它们都有真实的 `ohosArm64` 目标和 `harmonyMain`。验证工程使用独立的 KGP 类路径，并通过当前 Kotlin 版本的内部 preset 注册接口接入 OHOS。移植库的依赖替换作用于此验证工程。

## ARM64 HAP 与模拟器

```powershell
./gradlew.bat -p open-harmony verifyArm64Link
./gradlew.bat -p open-harmony assembleHap
```

Gradle 构建验证模块并检查 ELF 架构、Kotlin 导出符号和 `getpid` 系统依赖。DevEco Studio 的 Hvigor 和 ohpm 将该共享库、N-API 入口和 SDK 的 `libc++_shared.so` 打入 HAP，构建逐一核对包内的 ARM64 共享库。生成的工程和 HAP 位于 `open-harmony/build/hap/`。

Windows x64 可以在 WSL 中用 QEMU 的 TCG 模式启动 [OpenHarmony ARM64 镜像](https://github.com/harmony-contrib/ohos-qemu/releases/tag/v20261117)。在解压后的 `arm64_virt-phone` 目录运行 `bash launch/linux.sh --headless --accel tcg --audio none --hdc-port 15555`，等待系统和 HDC 启动。已验证的客体是 OpenHarmony 7.0.0.39，API 26。

```powershell
$hdc = 'C:/Tools/DevEco Studio/sdk/default/openharmony/toolchains/hdc.exe'
& $hdc tconn 127.0.0.1:15555
./gradlew.bat -p open-harmony verifyEmulator '-Pharmony.target=127.0.0.1:15555'
```

`verifyEmulator` 签名、安装并启动 HAP。Kotlin 探针验证 Worker、异常、GC、协程挂起和取消、跨线程调度、AtomicFU 线程锁、JSON 序列化往返、ByteString、应用目录文件读写和重命名、系统时区和夏令时。Gradle 核对应用日志中的 cinterop `getpid()` 和客体的 `pidof`，成功时输出 `PASS cinterop getpid=<PID> process.pid=<PID> coroutines=OK kotlinx=OK`。

## 升级上游

更新根版本目录后运行同一 Gradle 任务。Kotlin 工作区按版本和补丁内容隔离，移植库源码按各自的版本隔离。补丁或源集上下文变化时，修订 `upstream/patches/` 中对应的补丁或工件的 `adaptation/` 配置即可重跑。

## 工具链单独验证

```powershell
./gradlew.bat -p open-harmony verifyNativeSdk
./gradlew.bat -p open-harmony buildWindowsBaseline
```

`verifyNativeSdk` 使用 SDK 的 Clang 和 sysroot 链接 ARM64 C 探针。可用 `-Pharmony.kotlinClang` 指定 Kotlin 配套的 Clang，额外验证由它生成的 LLVM bitcode 和 AArch64 对象，再用配套 LLD 链接。

`buildWindowsBaseline` 用于从源码重建完整的上游 Windows 发行包，产物位于 `vendor/kotlin-<version>/kotlin-native/dist/`。此任务会编译宿主 JNI 库，需要 MSVC 和 Windows SDK。当前上游 Wrapper 的 Gradle JVM 为 JDK 21，构建辅助插件请求 JDK 17，可通过 `-Pharmony.jdk17` 传入路径。日常 `prepareToolchain` 使用同版本的官方宿主 DLL。

使用 Kotlin 配套的 Clang 编译 OHOS C++ 时，C++ 头文件和运行库应来自同一套 OHOS SDK。当前验证过的 SDK 使用 `native/llvm/include/libcxx-ohos/include/c++/v1`，可用 `-nostdinc++ -isystem <目录>` 选中这套头文件。链接沿用 SDK 的 OHOS libc++ 配置。
