# Kotlin/Native 内嵌资源

Rachel 的 `native`、`nativeLibrary`、`nativeExecutable` 和 `multiplatform` 模板会自动收集每个 Kotlin/Native 主编译使用的资源。把文件放在 `src/<源集>/resources` 中即可，例如 `src/nativeDesktopMain/resources/data/seed.bin`。目录由源集名称决定，无需配置 DSL。

每个目标沿其 `dependsOn` 关系收集源集。参与该目标的 `commonMain`、`nativeMain`、`nativeDesktopMain` 和目标专用源集都可以提供资源。更具体的源集可以覆盖父源集的同名文件，彼此没有继承关系的源集发生冲突时构建失败。项目依赖中的资源也会传递汇总，本模块文件优先于依赖，同一路径由多个依赖提供且本模块未覆盖时构建失败。合并结果位于 `build/nativeResources/<目标>/merged`。

Native Desktop、iOS 和 Harmony 的调用模块都依赖 `:ylcs-module:platform:native:resources` 并使用同一套函数。

```kotlin
import love.yinlin.platform.native.resources.NativeResources

val view = NativeResources.read("data/seed.bin")
val bytes = NativeResources.readBytes("data/seed.bin")
```

路径区分大小写，分隔符为 `/`。资源缺失时，两个函数都返回 `null`。最终链接时将汇总资源的原始字节和路径索引写入二进制的只读段，应用和库代码查询同一个索引。`read` 返回只读视图，通过 `size` 和 `view[index]` 访问，在承载资源的二进制保持加载期间有效。`readBytes` 和 `view.toByteArray()` 都会返回独立的 `ByteArray`，复制开销随资源大小增长。

需要把资源零拷贝地传给 C 接口时，可以显式选择加入 `UnsafeNativeResourceAccess`，用 `view.withUnsafePointer { pointer, size -> ... }` 借用原始地址。`pointer` 只适用于调用期间读取指定范围的 C 函数。调用方负责确保函数不会写入、释放或保留这个地址。

资源模块通过 cinterop 调用 C 查询函数。iOS 和 macOS 的 cinterop 在 Apple 构建主机上处理，Harmony 使用仓库配置的 Harmony Native 工具链。

同一个模块可以同时使用 `resources` 和 `composeResources`。Compose 资源继续使用 Compose 的访问接口。

Native 服务端的 `/resources/a/b/c` 读取内嵌键 `public/a/b/c`。例如，源码中的 `src/nativeDesktopMain/resources/public/a/b/c` 会通过这个 URL 提供。其他内嵌目录供服务端用 `NativeResources` 按键读取。磁盘上的 `public` 目录仍由 `/public` 路由提供。

跨模块路径汇总适用于 Gradle 项目依赖，使用统一 API 的最终 Native 二进制由 Rachel 的模板链接。

模块可以在 Native 模板中设置 `resources { compress = true }`，将自己提供的资源打入压缩载荷。默认保留原始字节，依赖模块各自决定压缩策略。最终链接保留一份统一索引，并分别保存原始载荷和压缩载荷。

使用压缩资源的程序须在启动时调用 `NativeResources.init()`，再让其他代码读取资源。初始化将压缩载荷一次性解压到原生内存，之后 `read` 和 `readBytes` 沿用原有接口。只有原始载荷的程序调用 `init()` 时无需解压。

压缩载荷使用原始 DEFLATE 格式，Native 解压器沿用 [zlib v1.3.1 中的 Puff](https://github.com/madler/zlib/tree/v1.3.1/contrib/puff)。
