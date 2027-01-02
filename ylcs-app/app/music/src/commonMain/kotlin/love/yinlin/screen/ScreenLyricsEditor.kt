package love.yinlin.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import love.yinlin.app
import love.yinlin.compose.Colors
import love.yinlin.compose.LocalColorVariant
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.bold
import love.yinlin.compose.data.*
import love.yinlin.compose.state.rememberDerivedState
import love.yinlin.compose.image.core.ImageOptions
import love.yinlin.compose.screen.BasicScreen
import love.yinlin.compose.ui.layout.ActionScope
import love.yinlin.compose.ui.container.OverlayAction
import love.yinlin.compose.ui.container.ThemeContainer
import love.yinlin.compose.ui.floating.DialogInput
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.image.Icon
import love.yinlin.compose.ui.image.LocalFileImage
import love.yinlin.compose.ui.input.PrimaryLoadingTextButton
import love.yinlin.compose.ui.input.SecondaryLoadingTextButton
import love.yinlin.compose.ui.input.Slider
import love.yinlin.compose.ui.text.FastFixedText
import love.yinlin.compose.ui.text.SimpleEllipsisText
import love.yinlin.coroutines.Coroutines
import love.yinlin.data.mod.ModResourceType
import love.yinlin.data.music.MusicInfo
import love.yinlin.exception.catchingError
import love.yinlin.lang.then
import love.yinlin.foundation.text.facade.MediaDuration
import love.yinlin.foundation.parser.lrc.Lrc
import love.yinlin.foundation.parser.lrc.LrcLine
import love.yinlin.foundation.parser.lrc.LrcMetadata
import love.yinlin.foundation.media.buildAudioPlayer
import kotlin.time.Duration.Companion.milliseconds

@Stable
class ScreenLyricsEditor(private val musicInfo: MusicInfo) : BasicScreen() {
    private val player = buildAudioPlayer(app.rawContext) {
        launch { loadMusic(true) }
    }

    private var isPlaying by mutableStateOf(false)
    private var position by mutableLongStateOf(0L)
    private var duration by mutableLongStateOf(0L)
    private val isPlayingFlow = MutableStateFlow(false)

    private val lyrics = mutableStateListOf<UUIDKey<LrcLine>>()
    private var currentIndex by mutableIntStateOf(-1)
    private var lastPosition: Long = 0L
    private val canSave by derivedStateOf { lyrics.size >= 5 }

    private val listState = LazyListState()

    override fun initialize() {
        launch {
            player.init()

            catchingError {
                require(player.isInit)
                loadMusic(false)

                val parser = Lrc.parse(musicInfo.path(app.modPath, ModResourceType.LineLyrics).readText()!!)
                lyrics.replaceAllByData(parser.lines)

                isPlayingFlow.collectLatest { value ->
                    isPlaying = value
                    duration = player.duration
                    if (value) {
                        while (this@launch.isActive) {
                            position = player.position
                            updatePosition(position)
                            delay(32.milliseconds)
                        }
                    }
                }
            }?.then { slot.tip.error("播放器加载失败") }
        }
    }

    override fun uninitialize() {
        player.release()
    }

    private suspend fun loadMusic(playing: Boolean) {
        player.load(musicInfo.path(app.modPath, ModResourceType.Audio), playing)
    }

    private fun updatePosition(newPosition: Long) {
        // 先检查是否位于当前句和下一句之间, 此分支命中率最高
        if (newPosition >= lastPosition) {
            val nextPosition1 = lyrics.getOrNullByData(currentIndex + 1)?.position ?: Long.MAX_VALUE
            val nextPosition2 = lyrics.getOrNullByData(currentIndex + 2)?.position ?: Long.MAX_VALUE
            lastPosition = newPosition
            if (newPosition < nextPosition1) return // 不需要更新
            else if (newPosition < nextPosition2) { // 前移
                ++currentIndex
                return
            }
        }
        else lastPosition = newPosition
        val targetIndex = lyrics.indexOfFirstByData { it.position > newPosition }
        currentIndex = if (targetIndex == -1) {
            if (currentIndex != lyrics.lastIndex) lyrics.lastIndex
            else return // 到达最后一句不需要更新
        }
        else if (targetIndex > 0) targetIndex - 1
        else -1
    }

    private suspend fun saveLyrics() {
        catchingError {
            Coroutines.io {
                val parser = Lrc(lyrics.data, LrcMetadata())
                musicInfo.path(app.modPath, ModResourceType.LineLyrics).writeText(parser.toString())
            }
            slot.tip.success("保存成功")
        }.errorTip
    }

    @Composable
    private fun MusicProgressLayout(modifier: Modifier = Modifier) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(Theme.padding.h),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val hasDuration by rememberDerivedState { duration != 0L }

            Icon(
                icon = if (isPlaying) Icons.Pause else Icons.Play,
                onClick = {
                    if (isPlaying) player.pause()
                    else player.play()
                    isPlayingFlow.value = !isPlaying
                }
            )
            FastFixedText("00:00", { MediaDuration(position) })
            Slider(
                value = if (duration == 0L) 0f else position / duration.toFloat(),
                onValueChangeFinished = { newProgress ->
                    launch {
                        player.seekTo((newProgress * duration).toLong())
                        isPlayingFlow.value = true
                    }
                },
                enabled = hasDuration,
                trackHeight = Theme.size.box4,
                trackColor = Colors.Gray3,
                activeColor = Colors.Green5,
                trackShape = Theme.shape.circle,
                showThumb = false,
                modifier = Modifier.weight(1f)
            )
            FastFixedText("00:00", { MediaDuration(duration) })
        }
    }

    @Composable
    private fun LyricsEditorLayout(modifier: Modifier = Modifier) {
        LazyColumn(
            modifier = modifier,
            state = listState
        ) {
            itemsIndexed(
                items = lyrics,
                key = { _, item -> item.key }
            ) { index, [item] ->
                val isCurrent = currentIndex == index
                val backgroundColor = if (isCurrent) Theme.color.primaryContainer.copy(alpha = 0.5f) else Theme.color.background
                val contentColor = if (isCurrent) Theme.color.onContainer else Theme.color.onBackground

                ThemeContainer(contentColor) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(backgroundColor).clickable { },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.fillMaxHeight().aspectRatio(1f).clickable {
                                lyrics.setByData(index) { it.copy(position = position) }
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon = Icons.Flag)
                        }

                        Column(
                            modifier = Modifier.weight(1f).clickable {
                                launch {
                                    val needPlay = player.isPlaying
                                    if (needPlay) player.pause()
                                    inputDialog.open(initText = item.text)?.then { text ->
                                        lyrics.setByData(index) { it.copy(text = text) }
                                    }
                                    if (needPlay) player.play()
                                }
                            }.padding(vertical = Theme.padding.v),
                            verticalArrangement = Arrangement.spacedBy(Theme.padding.v)
                        ) {
                            SimpleEllipsisText(
                                text = "${MediaDuration(item.position)}.${(item.position % 1000).toString().padStart(3, '0')}",
                                color = LocalColorVariant.current
                            )
                            SimpleEllipsisText(
                                text = item.text
                            )
                        }

                        ActionScope.Right.Container(
                            modifier = Modifier.padding(Theme.padding.eValue),
                            padding = Theme.padding.e
                        ) {
                            Icon(icon = Icons.Add, onClick = {
                                lyrics.addByData(index, LrcLine(position, "点击输入歌词行"))
                            })
                            Icon(icon = Icons.Delete, onClick = {
                                lyrics.removeAt(index)
                            })
                        }
                    }
                }
            }
        }
    }

    @Composable
    override fun BasicContent() {
        Column(modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(Theme.padding.value),
                horizontalArrangement = Arrangement.spacedBy(Theme.padding.h),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlayAction.Sync("返回", Icons.ArrowBack, onClick = ::onBack).Content(true)
                Row(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalArrangement = Arrangement.spacedBy(Theme.padding.h, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LocalFileImage(
                        source = musicInfo.path(app.modPath, ModResourceType.Record),
                        modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                        options = ImageOptions.Circular
                    )
                    SimpleEllipsisText(text = musicInfo.name, style = Theme.typography.v6.bold)
                }
                OverlayAction.Async("保存", Icons.Check, canSave, onClick = ::saveLyrics).Content(false)
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(Theme.padding.value9),
                horizontalArrangement = Arrangement.spacedBy(Theme.padding.h9),
                verticalArrangement = Arrangement.spacedBy(Theme.padding.v9)
            ) {
                PrimaryLoadingTextButton(text = "滚动到当前", icon = Icons.ArrowDownward, onClick = {
                    if (currentIndex in lyrics.indices) listState.animateScrollToItem(currentIndex)
                })
                PrimaryLoadingTextButton(text = "全局偏移", icon = Icons.SwapHoriz, onClick = {
                    val offset = offsetDialog.open("0")?.toLongOrNull() ?: 0L
                    if (offset == 0L) slot.tip.warning("偏移不是整数")
                    else lyrics.replaceAllByData(lyrics.mapByData { it.copy(position = it.position + offset) })
                })
                SecondaryLoadingTextButton(text = "导出到剪贴板", icon = Icons.Download, onClick = {
                    val lyricsText = Coroutines.cpu { Lrc(lyrics.data, LrcMetadata()).toString() }
                    if (app.copyText(lyricsText)) slot.tip.success("导出到剪贴板成功")
                    else slot.tip.warning("导出失败")
                })
                SecondaryLoadingTextButton(text = "导入LRC歌词", icon = Icons.Upload, onClick = {
                    val needPlay = player.isPlaying
                    if (needPlay) player.pause()
                    val lyricsText = importDialog.open()
                    if (lyricsText != null) {
                        val lrc = Lrc.parse(lyricsText)
                        if (lrc.isNotEmpty) {
                            lyrics.replaceAllByData(lrc.lines)
                            slot.tip.success("导入LRC歌词成功")
                        }
                        else slot.tip.warning("LRC歌词存在错误")
                    }
                    if (needPlay) player.play()
                })
            }

            MusicProgressLayout(modifier = Modifier.fillMaxWidth().padding(Theme.padding.value))
            LyricsEditorLayout(modifier = Modifier.fillMaxWidth().weight(1f))
        }
    }

    private val inputDialog = this land DialogInput(hint = "输入歌词行", maxLength = 32)
    private val offsetDialog = this land DialogInput(hint = "输入毫秒偏移量(-9000 ~ 9000)", maxLength = 5)
    private val importDialog = this land DialogInput(hint = "导入LRC歌词", maxLines = 10, minLines = 10)
}
