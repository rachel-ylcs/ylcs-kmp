---
description: 深入理解 Rachel 的字节读写、校验、压缩、加密、文本、数据结构、全文检索与解析器约束。
---

# 数据处理

<p class="rc-lead">数据处理模块的共同主题是“边界”：字节索引的边界、解压大小的边界、解析深度的边界、检索结果的顺序边界。理解这些边界，比记住 API 更重要。</p>

## 字节缓冲

`ByteArrayIO` 提供整数、字符串与大小端读写：

```kotlin title="共享底层数组"
val raw = ByteArray(4)
val wrapped = ByteArrayIO(raw)

wrapped.writeInt(0, 0x01020304)
assertContentEquals([1, 2, 3, 4], raw)

val created = ByteArrayIO(size = 2)
assertContentEquals([0, 0], created.bytes)
```

| 行为 | 语义 |
| --- | --- |
| `ByteArrayIO(raw)` | 不复制输入，写入会修改原数组 |
| `ByteArrayIO(size = n)` | 新建零初始化缓冲区 |
| 默认整数 | 大端 |
| 显式 `Endian.LITTLE` | 小端 |
| 越界/负长度 | 失败 |

读写索引与长度必须处于缓冲区范围内。需要独立副本时显式复制，不要假设构造函数会隔离输入。

## 校验值

`CRC32` 与 `Adler32` 用于校验值计算，不提供来源认证。校验值可以检测传输或存储中的意外变化，但不能抵抗主动篡改。

| 能力 | 适用 |
| --- | --- |
| CRC32 | 快速完整性校验 |
| CRC64 | XZ 等格式的完整性校验 |
| Adler32 | 轻量校验 |
| SHA2 / SHA3 | 密码学摘要 |
| SM3 | 国密摘要 |
| XXHash64 | 标准 xxHash64 字节散列 |

## 压缩

`CompressionCodec` 提供 `compress`、`decompress`、`maxCompressedSize`，以及写入调用方数组的 `compressPlaceable`、`decompressPlaceable`。

```kotlin title="Gzip 往返"
val codec = Gzip()
val source = "Hello, compression!".encodeToByteArray()
val encoded = codec.compress(source)
assertContentEquals(source, codec.decompress(encoded))
```

| 约束 | 说明 |
| --- | --- |
| 解压上限 | 默认存在单次解压上限，可按 codec 配置 |
| 输入输出 | `Placeable` 要求不是同一数组 |
| 返回值 | 返回实际写入长度，未使用区域不变 |
| 失败 | 已写入区域可能被修改 |
| 容量不足 | 通过压缩异常报告 |
| 损坏/截断 | 通过压缩异常报告 |

!!! warning "压缩不是加密"
    压缩只减少体积，不隐藏内容，也不提供完整性或来源认证。需要保密时使用加密，需要完整性时使用摘要或签名。

LZ4、Snappy 等格式必须与对应 codec 匹配。不能根据文件扩展名自动推断格式，也不要把一个 codec 的输出交给另一个 codec 解压。

### 增量压缩

`RLE`、`Deflate`、`Zlib` 和 `Gzip` 实现 `IncrementalCompressionCodec`。用 `newCompressor(output)` 或 `newDecompressor(output)` 创建独立会话，对已有缓冲区调用 `update(data, start, end)`，输入结束时调用 `finish()`。会话借用 `Sink`，由调用方刷新和关闭。增量解压可能在尾部校验前写出数据，`finish()` 成功后才能认为整条流有效。LZ4 和 Snappy 继续通过原始块接口处理完整数据块。

## 摘要与加密

```kotlin title="摘要"
val sha2 = SHA2()
val hex = sha2.encodeToHex("abc")
```

`SHA2.BitType`、`SHA3.BitType` 选择摘要位数，`encodeToHex` 支持大小写格式。模块还包含 MD5、SM3、XXHash64、Murmur3Base26Digest 与对称加密实现。

| 选择 | 注意 |
| --- | --- |
| SHA2 / SHA3 | 通用密码学摘要 |
| SM3 | 国密场景 |
| MD5 | 仅兼容旧协议，不用于密码存储 |
| XXHash64 | 标准 xxHash64 字节散列 |
| Murmur3Base26Digest | 自定义字符串 Base26 摘要 |
| 对称加密 | 密钥、模式、填充由协议定义 |

!!! danger "安全边界"
    编解码往返测试不证明协议安全。密码存储应使用专门的慢哈希与随机盐；密钥管理、随机数来源、重放保护与认证加密需要单独设计。

### 增量摘要与加解密

```kotlin
val sha = SHA2()
val digest = sha.newDigest().use {
    it.update(firstChunk, 0, firstChunk.size)
    it.update(secondChunk, 0, secondChunk.size)
    it.finish()
}
```

MD5、SM3、SHA2 和 SHA3 的会话以字节为输入。`Murmur3Base26Digest` 的会话按字符串片段输入，返回和现有字符串接口相同的结果。AES、RC4 和 XChaCha20 通过 `IncrementalCipher` 创建加密或解密会话，沿用现有模式和数据格式。AES 的 PKCS#7 解密在 `finish()` 检查填充，现有 XChaCha20 格式没有认证标签。

## 全文检索

`FullTextSearch<T>` 接收文档集合与字段提取器。默认字符串查询为忽略大小写的子串匹配；另有 `Exact`、`WholeWord`、`Prefix` 与 `Fuzzy` 模式，以及独立的 Regex 重载。

```kotlin title="检索"
val index = indexOf(
    ["Input", "PasswordInput InputState"],
    ["Button", "IconButton"],
    ["Other"],
)

assertEquals([0], index.search("input").ids())
assertEquals([0], index.search("InputState").ids())
assertEquals([1], index.search("Button").ids())
assertEquals([], index.search("missing").ids())
```

| 行为 | 说明 |
| --- | --- |
| 索引 | 内存结构，不包含数据库查询、持久索引或权限过滤 |
| 字段复制 | 构建时复制字段文本，并保留原 item 引用 |
| 修改 item | 不会自动更新索引 |
| 结果顺序 | 按输入文档顺序返回 |
| 多次命中 | 一个文档只返回一次 |
| `limit` | 在输入顺序上截取 |
| 相关度排序 | 不提供 |
| 空字符串 | 返回全部文档 |
| trim | 不自动执行 |
| 模糊距离 | 以 UTF-16 Char 为单位 |
| 交换相邻字符 | 按两次编辑计算 |

普通字符串不会解释正则元字符。子串要求命中同一字段中的连续内容，不跨字段拼接。分词由 `SearchTokenizer` 控制；自定义别名对 WholeWord、Prefix、Fuzzy 的影响与对 Contains / Exact 的影响不同。

## 文本差异

```kotlin title="行级与字符级差异"
val result = Diff.compare("line1\nline2\nline3", "line1\nchanged\nline3")
val block = result.blocks.single()
assertEquals(DiffBlockType.Replace, block.type)
val characters = result.characterDiff(block)
assertEquals(block.oldText, characters.restoreOld())
assertEquals(block.newText, characters.restoreNew())
```

| 行为 | 说明 |
| --- | --- |
| 区块 | 连续删除与插入合并为 `Replace`，配合 `oldStart`/`newStart` 可生成补丁 |
| 行文本 | 不包含换行符；末尾换行差异由 `oldEndsWithNewline`、`newEndsWithNewline` 表示 |
| 稳定性 | 相同输入产生相同区块与行脚本 |
| 行级上限 | `maxWork` 超出时抛出 `DiffLimitExceededException` |
| 字符级上限 | `maxCharWork` 超出时退化为整段删除与插入，`complete = false` |

`Diff.compare` 先裁剪公共前后缀，再对中间部分执行 Myers 算法；`Diff.compare(List<String>, List<String>)` 用于已拆分的行。

## 语义版本

`SemVer.parse` 严格解析 SemVer 2.0，`Version` 的 `equals`/`hashCode` 与比较一致地忽略构建元数据。`SemVer.parseRange` 接受 `^`、`~`、`~>`、比较符、通配符（`x`/`X`/`*` 与省略组件）、`a - b` 区间和 `||` 并集。

```kotlin title="版本范围"
val range = SemVer.parseRange("^1.2.3 || >=2.0.0 <3.0.0")
assertTrue("1.3.0" in range)
assertFalse("1.2.4-beta.1" in range)
assertTrue(range.test(SemVer.parse("1.2.4-beta.1"), includePrerelease = true))
```

| 规则 | 说明 |
| --- | --- |
| 预发布 | 默认排除；仅当同一比较器组包含相同 `major.minor.patch` 的预发布比较器时允许 |
| `includePrerelease` | 关闭上述限制 |
| 上界通配 | 使用 `-0` 预发布上界，如 `1.2.x` 为 `>=1.2.0 <1.3.0-0` |
| 组合 | 空白分隔为“与”，`\|\|` 分隔为“或”，空范围视为 `*` |

写入范围可使用 `VersionRange.toString()`，输出规范化比较器序列。

## 数据结构

`PriorityQueue<T>` 由比较器决定优先级，相同优先级按入队顺序出队：

```kotlin
val queue = PriorityQueue.priorityQueueOf(5, 1, 3)
assertEquals(1, queue.dequeue())
```

`UnionFind` 以整数索引管理不相交集合，`find` 路径压缩、`union` 按大小合并；越界索引抛出 `IndexOutOfBoundsException`。

## 命令行参数

`Arguments` 保留键名前缀与大小写，支持引号、转义、空标志与重复值：

```kotlin title="解析"
val args = Arguments("enabled a=123")
assertNull(args.executable)
assertSame(Argument.Empty, args["enabled"])
assertEquals(123, args["a"].Int)
```

| 边界 | 说明 |
| --- | --- |
| 可执行程序 | 只有第一项可能识别为 executable |
| `--version` | 不会自动改名为 `version` |
| `Argument.Empty` | 与空字符串不同 |
| 重复键 | 可形成 `Argument.Values` |

`ServerEngine` 使用自己的 `--key=value` 解析逻辑，没有直接采用此解析器。

## TOML 与 YAML

两者提供文档树、标量扩展、对象/数组 DSL 与写入器：

```kotlin title="TOML"
val document = toml {
    "name" with "ylcs"
    "version" with 1
    obj("server") {
        "enabled" with true
        "port" with 8080
    }
    arr("products") {
        obj { "name" with "one" }
        obj { "name" with "two" }
    }
}
```

```kotlin title="YAML"
val root = buildYamlObject {
    "name" with "demo"
    "nullable" with null
    obj("server") { "port" with 8080 }
}
```

| 配置 | 默认行为 |
| --- | --- |
| TOML | 采用 TOML 1.1；深度与节点数有限制 |
| YAML | 拒绝重复键；支持 merge keys；别名与节点数有限制 |

需要不同限制时创建带配置的 `Toml` / `Yaml` 实例。写入器输出文档模型，不保证保留原始注释、空白或全部排版。

## CSV、INI 与 Properties

```kotlin title="CSV"
val table = csv {
    header("name", "note")
    row("a,b", "line1\nline2")
}
assertEquals(table, Csv.parse(Csv.encodeToString(table)))
```

```kotlin title="INI 与 Properties"
val iniDocument = ini {
    "name" with "demo"
    section("server") { "port" with 8080 }
}
val propertiesDocument = properties {
    "name" with "demo"
    "enabled" with true
}
```

| 格式 | 解析与写入规则 |
| --- | --- |
| CSV | 表头可选，支持引号内换行与 `""` 转义，提供 `CsvReader` 逐记录读取与行列诊断 |
| INI | 节、键值、行首注释与空值；重复节默认合并，重复键默认覆盖，均可配置为拒绝或保留首值 |
| Properties | Java Properties 的分隔符、注释、续行、转义与 Unicode 转义；字节输入可选 ISO-8859-1 或 UTF-8 |

两者都不保证保留注释和原始空白。读取大文件时，CSV 可使用逐记录的 `CsvReader`；其余模块通过 `parse` 解析完整文本，写入时通过 `encodeToString` 生成规范化的字符串。

## XML 与 SVG

`XmlReader` 提供拉式事件读取；`XmlConfiguration` 限制深度与单元素属性数量：

```kotlin title="XML"
val reader = Xml.Default.reader("<root xmlns=\"urn:demo\"><item id=\"1\">text</item></root>")
val events = buildList {
    while (true) {
        val event = reader.next() ?: break
        add(event)
    }
}
```

- 事件类型为 `StartElement`、`EndElement`、`Text` 与 `CData`；自闭合元素只产生 `StartElement(empty = true)`。
- `XmlName` 携带已解析的 `prefix` 与 `namespaceUri`；未带前缀的属性不继承默认命名空间。
- 注释、处理指令与 DOCTYPE 被跳过；实体引用与换行在读取时规范化。
- 校验 XML 声明只能位于文档开头且 `version="1.0"`，可选 `encoding` 与 `standalone`；校验字面控制字符、孤立代理项、字符数据中的 `]]>`、DOCTYPE 边界与唯一性，以及保留命名空间绑定。
- 仅预定义实体与数字字符引用会被展开；DOCTYPE 内部声明的自定义实体与外部实体不解析，字节输入按 UTF-8 解码。
- 错误通过带行列与偏移的 `XmlParseException` 报告。

`Svg` 借助 XML 读取器输出共享矢量模型：

```kotlin title="SVG"
val document = Svg.parse(source)
val roundTrip = Svg.parse(Svg.encodeToString(document))
assertEquals(document, roundTrip)
```

| 部分 | 模型 |
| --- | --- |
| 文档 | `SvgDocument` 保存 `viewBox`、`width`、`height`、`preserveAspectRatio` 与根 `SvgGroup` |
| 图形元素 | `SvgPath`、`SvgRect`、`SvgCircle`、`SvgEllipse`、`SvgLine`、`SvgPolyline`、`SvgPolygon` |
| 文本元素 | `SvgText`、`SvgTextSpan`、`SvgTextPath`，文本、`tspan` 与 `textPath` 按原始顺序保留 |
| 嵌入与引用 | `SvgImage`、`SvgUse`、`SvgSymbol`、`SvgAnchor`、`SvgNestedSvg`、`SvgSwitch` |
| 资源定义 | `SvgDefs`、`SvgLinearGradient`、`SvgRadialGradient`、`SvgGradientStop`、`SvgClipPath`、`SvgMask`、`SvgPattern`、`SvgMarker`、`SvgFilter` |
| 描述信息 | `SvgTitle`、`SvgDesc`、`SvgMetadata` |
| 未知元素 | `SvgRawElement` 保留元素名、附加属性、子元素与文本 |
| 路径 | `SvgPathCommand` 覆盖 `M/L/H/V/C/S/Q/T/A/Z` 及相对命令，保留原始指令含义 |
| 变换 | `SvgTransform` 保存操作列表，`matrix` 给出组合后的 2D 仿射矩阵 |
| 外观 | `SvgStyle` 记录填充、描边、透明度、字体、文本锚点与引用类表现属性，`style` 声明覆盖同名属性 |

`href` 同时接受 `href` 与 `xlink:href`。外来命名空间的子树会被跳过；未知的 SVG 元素由 `SvgRawElement` 保留，不会丢失文档结构。`SvgConfiguration` 的 `maxElements`、`maxPathCommands` 与底层 `XmlConfiguration` 共同限制输入规模；XML 语法错误由 `XmlParseException` 报告，SVG 语义错误由 `SvgParseException` 报告。

## Markdown

Markdown 模块处理语法树与文档文本。UI 富文本由独立的 `compose:components:rich-text` 提供，二者不是同一个渲染入口。

```kotlin title="构建"
val doc = markdown {
    h1 { +"Markdown" }
    blockquote { p("A quote") }
    table {
        header("Feature", "State")
        tr("DSL", "ready")
    }
}
assertEquals(doc, Markdown.parse(Markdown.encodeToString(doc)))
```

默认启用表格、任务列表与删除线，并限制深度、节点数与源文本长度。语法树可解析、可写入，不代表转换为 HTML 后已经过净化。

!!! warning "Markdown 转 HTML 需要内容策略"
    展示层仍需定义链接协议、图片加载、HTML 白名单与脚本处理策略。不要直接把不可信 Markdown 转换为未净化的 HTML。

## LRC

`Lrc.parse` 返回时间行与元数据，`plainText` 仅返回歌词文本，`toString()` 写回 LRC。解析得到时间行不等于建立播放时钟；逐字动画、偏移与播放状态属于业务层。

跨模块复用时传递解析后的数据模型，避免在重组中反复解析整份歌词。

## 性能与内存

| 场景 | 建议 |
| --- | --- |
| 大文件 | 使用流式读写，避免完整读入内存 |
| 解压 | 设置合理上限，防止压缩炸弹 |
| 检索 | 控制字段数量与文档规模，避免在 UI 线程构建 |
| 解析 | 限制深度、节点数与源文本长度 |
| 字节缓冲 | 明确是否需要复制，避免共享底层数组引发意外修改 |
| 摘要 | 大文件分块计算，避免一次性读取 |

## 安全清单

- [ ] 压缩数据有解压上限与格式校验；
- [ ] 不可信输入不直接进入正则或解析器深层递归；
- [ ] 用户输入不拼接为文件路径或 SQL 结构；
- [ ] 密码、令牌与密钥不写入日志；
- [ ] 摘要用于完整性时，明确是否还需要认证；
- [ ] Markdown、HTML 与富文本有内容处理策略。

## 下一步

继续阅读[平台与 FFI](platform.md)，了解系统集成与资源所有权。
