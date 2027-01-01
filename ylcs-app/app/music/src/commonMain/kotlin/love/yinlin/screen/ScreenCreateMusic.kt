package love.yinlin.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastJoinToString
import love.yinlin.app
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.bold
import love.yinlin.compose.graphics.ImageQuality
import love.yinlin.compose.ds.DataSourceMusic
import love.yinlin.compose.state.mutableRefStateOf
import love.yinlin.compose.graphics.PlatformImage
import love.yinlin.compose.graphics.crop
import love.yinlin.compose.graphics.decode
import love.yinlin.compose.graphics.encode
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.container.ReplaceableBox
import love.yinlin.compose.ui.floating.DialogCrop
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.image.LoadingIcon
import love.yinlin.compose.ui.image.WebImage
import love.yinlin.compose.ui.node.dashBorder
import love.yinlin.compose.ui.text.Input
import love.yinlin.compose.ui.text.InputState
import love.yinlin.compose.ui.text.SimpleEllipsisText
import love.yinlin.compose.ui.text.Text
import love.yinlin.coroutines.Coroutines
import love.yinlin.data.MimeType
import love.yinlin.data.mod.ModResourceType
import love.yinlin.data.music.MusicInfo
import love.yinlin.exception.catchingError
import love.yinlin.foundation.fs.File
import love.yinlin.lang.then
import love.yinlin.foundation.text.facade.MediaDuration
import love.yinlin.serialization.toJsonString
import love.yinlin.foundation.parser.lrc.Lrc
import love.yinlin.startup.StartupMusicPlayer
import love.yinlin.time.Clock
import love.yinlin.uri.ImplicitUri
import love.yinlin.compose.image.standard.FileImageInput

@Stable
class ScreenCreateMusic : Screen() {
    @Stable
    private class MusicInfoState {
        val id = InputState(Clock.CurrentLong.toString(), maxLength = 32, imeAction = ImeAction.Next)
        val name = InputState(maxLength = 32, imeAction = ImeAction.Next)
        val author = InputState(app.config.userProfile?.name ?: "", maxLength = 32, imeAction = ImeAction.Next)
        val singer = InputState(maxLength = 32, imeAction = ImeAction.Next)
        val lyricist = InputState(maxLength = 32, imeAction = ImeAction.Next)
        val composer = InputState(maxLength = 32, imeAction = ImeAction.Next)
        val album = InputState(maxLength = 32, imeAction = ImeAction.Next)
        val lyrics = InputState("", maxLines = 5)
        var record: String? by mutableStateOf(null)
        var background: String? by mutableStateOf(null)
        var audioUri: ImplicitUri? by mutableRefStateOf(null)

        val canSubmit by derivedStateOf {
            id.isSafe && name.isSafe && singer.isSafe && lyricist.isSafe && composer.isSafe &&
                    album.isSafe && lyrics.isSafe && record != null && background != null && audioUri != null
        }
    }

    private val mp by derivedStateOf { app.requireClassOrNull<StartupMusicPlayer>() }

    private val input = MusicInfoState()

    private suspend fun pickPicture(aspectRatio: Float, onPicAdd: (File) -> Unit) {
        val file = app.picker.pickPicture()?.use { source ->
            app.createTempFile { sink -> source.transferTo(sink) > 0L }
        }
        if (file != null) {
            cropDialog.open(source = ImageSource(FileImageInput(file)), aspectRatio = aspectRatio)?.then { rect ->
                app.createTempFile { sink ->
                    val image = PlatformImage.decode(file.readByteArray()!!)!!
                    image.crop(rect)
                    sink.write(image.encode(quality = ImageQuality.Full)!!)
                    true
                }?.then(onPicAdd)
            }
        }
    }

    private fun prepareLyrics(lyrics: String): Lrc {
        // 首先尝试 lrc 解析
        val lrcParser = Lrc.parse(lyrics)
        if (lrcParser.isNotEmpty) return lrcParser
        // 手动添加lrc
        val items = lyrics.splitToSequence(Regex("\\r?\\n")).filter { it.isNotBlank() }.toList()
        // 假定歌词至少有 5 行
        require(items.size > 5) { "歌词至少包含 5 行" }
        var currentTime = 1000L // 从第一秒开始
        val step = (60000L / items.size).fastCoerceAtLeast(100L) // 假定歌曲为 1 分钟
        val newLyrics = items.fastJoinToString("\n") { text ->
            currentTime += step
            "[${MediaDuration(currentTime)}.00]$text"
        }
        val customParser = Lrc.parse(newLyrics)
        require(customParser.isNotEmpty) { "歌词文件非法" }
        return customParser
    }

    private suspend fun submit() {
        // 能够确定新加入的歌曲不会与所有现有ID重复, 所以不需要重载及播放判断
        val player = mp ?: return
        slot.loading.open {
            catchingError {
                // 1. 检查ID
                val id = input.id.text
                val name = input.name.text
                require(id !in DataSourceMusic.library) { "ID已存在" }
                require(id.all { it.isLetterOrDigit() }) { "ID仅能由字母或数字构成" }
                // 2. 检查歌词
                val lyrics = Coroutines.cpu { prepareLyrics(input.lyrics.text) }
                // 3. 检查文件
                val audioFile = input.audioUri
                val recordFile = input.record
                val backgroundFile = input.background
                require(audioFile != null && recordFile != null && backgroundFile != null) { "资源文件异常" }

                val info = MusicInfo(
                    version = "1.0",
                    author = input.author.text,
                    id = id,
                    name = name,
                    singer = input.singer.text,
                    lyricist = input.lyricist.text,
                    composer = input.composer.text,
                    album = input.album.text,
                    chorus = null
                )

                Coroutines.io {
                    // 4. 生成目录
                    val modPath = app.modPath
                    val musicPath = File(modPath, id)
                    musicPath.mkdir()
                    // 5. 写入配置
                    info.path(modPath, ModResourceType.Config).writeText(info.toJsonString())
                    // 6. 写入音频
                    info.path(modPath, ModResourceType.Audio).write { sink ->
                        audioFile.read { source -> source.transferTo(sink) }
                    }
                    // 7. 写入封面
                    File(recordFile).writeTo(info.path(modPath, ModResourceType.Record))
                    // 8. 写入壁纸
                    File(backgroundFile).writeTo(info.path(modPath, ModResourceType.Background))
                    // 9. 写入歌词
                    info.path(modPath, ModResourceType.LineLyrics).writeText(lyrics.toString())
                }
                // 10. 更新曲库
                DataSourceMusic.library[id] = info // 一定是新歌, 不需要reloadMusicInfo
                player.reloadPlaylistByAdd(id, player.checkReloadPlaylistByAdd(id))
                pop()
            }.warningTip
        }
    }

    override val title: String = "创建MOD"

    @Composable
    override fun RowScope.RightActions() {
        LoadingIcon(icon = Icons.Check, tip = "创建", enabled = input.canSubmit, onClick = ::submit)
    }

    @Composable
    override fun Content() {
        Column(
            modifier = Modifier
                .padding(LocalImmersivePadding.current)
                .fillMaxSize()
                .padding(Theme.padding.eValue)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v)
        ) {
            Input(
                state = input.id,
                hint = "唯一ID(仅字母或数字)",
                modifier = Modifier.fillMaxWidth()
            )
            Input(
                state = input.author,
                hint = "作者",
                modifier = Modifier.fillMaxWidth()
            )
            Input(
                state = input.name,
                hint = "歌名",
                modifier = Modifier.fillMaxWidth()
            )
            Input(
                state = input.singer,
                hint = "演唱",
                modifier = Modifier.fillMaxWidth()
            )
            Input(
                state = input.lyricist,
                hint = "作词",
                modifier = Modifier.fillMaxWidth()
            )
            Input(
                state = input.composer,
                hint = "作曲",
                modifier = Modifier.fillMaxWidth()
            )
            Input(
                state = input.album,
                hint = "专辑",
                modifier = Modifier.fillMaxWidth()
            )
            Input(
                state = input.lyrics,
                hint = "LRC格式歌词",
                modifier = Modifier.fillMaxWidth()
            )

            SimpleEllipsisText(text = "封面", style = Theme.typography.v6.bold)
            ReplaceableBox(
                value = input.record,
                onReplace = {
                    launch {
                        pickPicture(1f) { input.record = it.path }
                    }
                },
                onDelete = { input.record = null }
            ) { uri ->
                WebImage(
                    source = uri,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(Theme.size.image5)
                )
            }

            SimpleEllipsisText(text = "背景", style = Theme.typography.v6.bold)
            ReplaceableBox(
                value = input.background,
                onReplace = {
                    launch {
                        pickPicture(0.5625f) { input.background = it.path }
                    }
                },
                onDelete = { input.background = null }
            ) { uri ->
                WebImage(
                    source = uri,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.width(Theme.size.image5).aspectRatio(0.5625f)
                )
            }

            SimpleEllipsisText(text = "音源", style = Theme.typography.v6.bold)
            ReplaceableBox(
                value = input.audioUri,
                onReplace = {
                    launch {
                        input.audioUri = app.picker.pickPath(
                            mimeType = [MimeType.AUDIO],
                            filter = ["*.mp3", "*.flac", "*.m4a", "*.wav"]
                        )
                    }
                },
                onDelete = { input.audioUri = null }
            ) { uri ->
                Box(
                    modifier = Modifier.dashBorder(Theme.border.v5, Theme.color.primary, Theme.shape.v7).padding(Theme.padding.value9),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = uri.path)
                }
            }
        }
    }

    private val cropDialog = this land DialogCrop()
}
