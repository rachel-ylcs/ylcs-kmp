package love.yinlin.mod

import androidx.compose.runtime.Stable
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.readByteArray
import kotlinx.io.readTo
import love.yinlin.coroutines.Coroutines
import love.yinlin.coroutines.MainCoroutine
import love.yinlin.data.mod.ModInfo
import love.yinlin.data.mod.ModMetadata
import love.yinlin.data.mod.ModResourceType
import love.yinlin.data.music.MusicInfo
import love.yinlin.encoding.convert
import love.yinlin.enums.enumNull
import love.yinlin.exception.catchingNull
import love.yinlin.foundation.fs.File
import love.yinlin.serialization.parseJsonValue
import love.yinlin.serialization.toJsonString
import kotlin.random.Random

object ModFactory {
    private const val MAGIC = 1211
    private const val INTERVAL = 1024 * 64
    const val VERSION = 5

    @Stable
    class Merge(
        private val mediaPaths: List<File>,
        private val sink: Sink,
        private val info: ModInfo = ModInfo()
    ) {
        companion {
            context(src: Sink)
            private fun writeLengthString(str: String) {
                val bytes = str.convert()
                src.writeInt(bytes.size)
                src.write(bytes)
            }
        }

        constructor(mediaPath: File, sink: Sink) : this([mediaPath], sink)

        private suspend fun Sink.writeMetadata() {
            Coroutines.io {
                writeInt(MAGIC) // 写文件头
                writeInt(VERSION) // 写版本号
                writeInt(mediaPaths.size) // 写媒体数
                writeLengthString(info.toJsonString()) // 写额外信息
            }
        }

        private suspend fun Sink.writeResource(resourcePath: File, resource: ModResourceType) {
            Coroutines.io {
                writeLengthString(resource.type)
                val resLength = resourcePath.fileSize().toInt()
                require(resLength > 0) { "资源长度非法 $resourcePath Length: $resLength" }
                val times = resLength / INTERVAL
                val remain = resLength - times * INTERVAL
                writeInt(resLength) // 写资源长度
                // 写资源数据
                resourcePath.read { source ->
                    repeat(times) {
                        source.readTo(this@writeResource, INTERVAL.toLong())
                        writeByte(Random.nextInt(127).toByte())
                    }
                    if (remain > 0) source.readTo(this@writeResource, remain.toLong())
                }
            }
        }

        private suspend fun Sink.writeMedia(mediaPath: File, filters: List<ModResourceType>) {
            Coroutines.io {
                // 先读 config
                val configPath = File(mediaPath, ModResourceType.Config.filename)
                val musicInfo = configPath.readText()!!.parseJsonValue<MusicInfo>()
                writeLengthString(musicInfo.id) // 写媒体ID

                val resourcePaths: MutableList<Pair<File, ModResourceType>> = []
                for (path in mediaPath.list()) {
                    val type: ModResourceType? = enumNull(path.nameWithoutExtension) { it.type }
                    if (path.extension == ModResourceType.RES_EXT && type != null && type in filters) {
                        resourcePaths += path to type
                    }
                }
                writeInt(resourcePaths.size) // 写资源数

                // 写资源
                for ([path, type] in resourcePaths) {
                    writeResource(path, type)
                }
            }
        }

        suspend fun process(
            filters: List<ModResourceType>,
            @MainCoroutine onProcess: (index: Int, total: Int, name: String) -> Unit
        ) {
            sink.writeMetadata()
            for ([index, mediaPath] in mediaPaths.withIndex()) {
                sink.writeMedia(mediaPath, filters)
                Coroutines.main {
                    onProcess(index, mediaPaths.size, mediaPath.name)
                }
            }
        }
    }

    @Stable
    abstract class BaseRelease(protected val source: Source) {
        companion {
            context(src: Source)
            fun readLengthString(): String {
                val length = src.readInt()
                require(length >= 0) { "MOD文件已破坏" }
                val bytes = src.readByteArray(length)
                return bytes.convert()
            }
        }

        protected suspend fun Source.readMetadata(): ModMetadata = Coroutines.io {
            val magic = readInt() // 读文件头
            require(magic == MAGIC) { "非MOD文件" }
            val version = readInt() // 读版本
            require(version == VERSION) { "不兼容的MOD版本 APP: $VERSION, MOD: $version" }
            val mediaNum = readInt() // 读媒体数
            require(mediaNum >= 0) { "MOD文件已破坏" }
            val info = catchingNull { readLengthString().parseJsonValue<ModInfo>() }
            require(info != null) { "MOD文件已破坏" }
            ModMetadata(version, mediaNum, info)
        }
    }

    @Stable
    class Release(
        source: Source,
        private val savePath: File
    ) : BaseRelease(source) {
        @Stable
        data class ReleaseResult(
            val metadata: ModMetadata,
            val medias: List<String>
        )

        private suspend fun Source.readResource(mediaPath: File) = Coroutines.io {
            val resName = readLengthString() // 读资源名称
            val type: ModResourceType? = enumNull(resName) { it.type }
            require(type != null) { "未知资源类型: $resName" }
            val resLength = readInt() // 读资源长度
            require(resLength > 0) { "资源长度非法 Length: $resLength" }
            val times = resLength / INTERVAL
            val remain = resLength - times * INTERVAL
            // 读资源数据
            File(mediaPath, type.filename).write { sink ->
                repeat(times) {
                    readTo(sink, INTERVAL.toLong())
                    val _ = readByte()
                }
                if (remain > 0) readTo(sink, remain.toLong())
            }
        }

        private suspend fun Source.readMedia(): String = Coroutines.io {
            val id = readLengthString() // 读媒体ID
            val mediaPath = File(savePath, id)
            mediaPath.mkdir()
            val resourceNum = readInt() // 读资源数
            repeat(resourceNum) {
                readResource(mediaPath)
            }
            id
        }

        suspend fun process(@MainCoroutine onProcess: (index: Int, total: Int, id: String) -> Unit): ReleaseResult {
            val metadata = source.readMetadata()
            val ids: MutableList<String> = []
            repeat(metadata.mediaNum) { index ->
                val id = source.readMedia()
                ids += id
                Coroutines.main {
                    onProcess(index, metadata.mediaNum, id)
                }
            }
            return ReleaseResult(metadata, ids)
        }
    }

    @Stable
    class Preview(source: Source) : BaseRelease(source) {
        @Stable
        data class ResourceItem(
            val type: ModResourceType,
            val length: Int
        )

        @Stable
        data class MediaItem(
            val id: String,
            val config: MusicInfo?,
            val resources: List<ResourceItem>
        )

        @Stable
        data class PreviewResult(
            val metadata: ModMetadata,
            val medias: List<MediaItem>
        )

        private suspend fun Source.previewResource(): Pair<ResourceItem, MusicInfo?> = Coroutines.io {
            val resName = readLengthString() // 读资源名称
            val type: ModResourceType? = enumNull(resName) { it.type }
            require(type != null) { "未知资源类型: $resName" }
            val resLength = readInt() // 读资源长度
            require(resLength > 0) { "资源长度非法 Length: $resLength" }
            val times = resLength / INTERVAL
            val config = if (type == ModResourceType.Config) { // 读取媒体配置
                val bytes = ByteArray(resLength)
                readTo(bytes)
                bytes.convert().parseJsonValue<MusicInfo>()
            }
            else { // 跳过资源数据
                skip((resLength + times).toLong())
                null
            }
            ResourceItem(type, resLength) to config
        }

        private suspend fun Source.previewMedia(): MediaItem = Coroutines.io {
            val id = readLengthString() // 读媒体ID
            val resourceNum = readInt() // 读资源数
            val resources: MutableList<ResourceItem> = []
            var mainConfig: MusicInfo? = null
            repeat(resourceNum) {
                val [resource, config] = previewResource()
                resources += resource
                if (config != null) mainConfig = config
            }
            MediaItem(id, mainConfig, resources)
        }

        suspend fun process(): PreviewResult {
            val metadata = source.readMetadata()
            val medias: MutableList<MediaItem> = []
            repeat(metadata.mediaNum) {
                medias += source.previewMedia()
            }
            return PreviewResult(metadata, medias)
        }
    }
}
