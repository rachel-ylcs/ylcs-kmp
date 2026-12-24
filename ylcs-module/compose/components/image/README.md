# 异步图片

`BasicImage` 通过 `ImageSource` 加载图片。ICO 和内嵌视频的实况照片可以直接使用现有的文件、网络、资源和字节输入。

```kotlin
BasicImage(ImageSource.from("https://example.com/app.ico"))
BasicImage(ImageSource.LocalFile(motionPhotoFile))

val livePhoto = remember(photoBytes, videoBytes) { ImageSource.LivePhoto(photoBytes, videoBytes) }
BasicImage(livePhoto)
BasicImage(ImageSource.LivePhoto.Network(ImageSource.Network(coverUrl), ImageSource.Network(clipUrl)))
```

- ICO 支持同一文件内的多尺寸图标、嵌入 PNG 和常见 DIB。优先选取满足布局尺寸的最小条目。没有目标尺寸时优先使用最大条目。
- Android Motion Photo 支持 JPEG 尾部的 MP4/MOV，以及 HEIC/AVIF 的 `mpvd` 容器。JPEG 按实际视频载荷识别，也可处理视频前后的厂商标记、增益图和尾注。
- Apple 和 vivo/iQOO 等双文件导出通过 `ImageSource.LivePhoto` 显式配对。自定义 `ImageInput` 可以返回 `ImageInputData(photo, video, origin)`。单图单视频的 ZIP 实况包也可以直接加载，包括同结构的 `.livp` 导出包。
- 微信、微博和小红书等渠道保存的文件按实际容器识别。业务端取得独立的封面和视频媒体 URL 时，可以用 `ImageSource.LivePhoto.Network`，两份资源可分别传请求头。静态转存文件只能显示其中的封面。
- Android、iOS、桌面 JVM、Native Desktop、Web 和 OpenHarmony 都有视频取帧实现。取帧依赖系统或浏览器的编解码器。Linux 桌面的后端需要 GStreamer 和对应编码插件。目标能读取视频而无法读取 HEIF/AVIF 封面时，会以视频首帧代替。无法读取短片而封面可用时仍显示封面。

实况照片通过图片组件静音播放一次，结束后回到封面。使用 `ImageOptions.DisableAnimate` 停留在封面。图片输入的字节预算同时约束两份配对资源和 ZIP 解压后的内容。

桌面格式测试运行 `:ylcs-module:compose:components:image:desktopTest`。桌面基准类 `ImageDecodeBenchmark` 在 `:ylcs-module:benchmark` 中测量 PNG/ICO 缩略图和实况短片打开及取帧。
