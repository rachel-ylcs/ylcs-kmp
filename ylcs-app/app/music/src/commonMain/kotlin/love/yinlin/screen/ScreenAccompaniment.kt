package love.yinlin.screen

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import love.yinlin.app
import love.yinlin.app.music.resources.Res
import love.yinlin.app.music.resources.img_music_record
import love.yinlin.compose.*
import love.yinlin.compose.state.rememberDerivedState
import love.yinlin.compose.state.rememberRefState
import love.yinlin.compose.state.rememberValueState
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.image.Icon
import love.yinlin.compose.ui.image.Image
import love.yinlin.compose.ui.image.LocalFileImage
import love.yinlin.compose.ui.input.Slider
import love.yinlin.compose.ui.node.*
import love.yinlin.compose.ui.text.FastFixedText
import love.yinlin.compose.ui.text.SimpleClipText
import love.yinlin.compose.window.rememberFocusWindowState
import love.yinlin.coroutines.Coroutines
import love.yinlin.data.mod.ModResourceType
import love.yinlin.data.music.MusicInfo
import love.yinlin.exception.catchingError
import love.yinlin.lang.then
import love.yinlin.foundation.text.facade.MediaDuration
import love.yinlin.foundation.media.buildAudioPlayer
import love.yinlin.foundation.media.lyrics.LyricsEngine
import love.yinlin.foundation.media.lyrics.LyricsEngineHost
import love.yinlin.foundation.media.lyrics.LyricsEngineType
import kotlin.time.Duration.Companion.milliseconds

@Stable
class ScreenAccompaniment(private val music: MusicInfo, engineType: LyricsEngineType) : Screen() {
    private val player = buildAudioPlayer(app.rawContext, ::resetPlayer)
    private val engine = LyricsEngine.clone(engineType)
    private val engineHost = LyricsEngineHost {
        player.seekTo(it)
        isPlayingFlow.value = true
    }

    private var isPlaying by mutableStateOf(false)
    private var position by mutableLongStateOf(0L)
    private var duration by mutableLongStateOf(0L)

    private val isPlayingFlow = MutableStateFlow(false)

    private val blurState = BlurState()

    override val title: String = "伴奏"

    override fun initialize() {
        launch {
            player.init()

            catchingError {
                require(player.isInit)
                player.load(music.path(app.modPath, ModResourceType.Accompaniment), false)

                Coroutines.io {
                    engine.load(music.path(app.modPath))
                }

                isPlayingFlow.collectLatest { value ->
                    isPlaying = value
                    duration = player.duration
                    if (value) {
                        while (this@launch.isActive) {
                            val newPosition = player.position
                            position = newPosition
                            duration = player.duration
                            engine.update(newPosition)
                            delay(engine.interval.milliseconds)
                        }
                    }
                    else position = player.position
                }
            }?.then { slot.tip.error("播放器加载失败") }
        }
    }

    override fun uninitialize() {
        player.release()
    }

    private fun resetPlayer() {
        player.seekTo(0L)
    }

    @Composable
    private fun MusicCover(modifier: Modifier = Modifier) {
        var animationRecord by rememberRefState { Animatable(0f) }
        var lastDegree by rememberValueState(0f)
        val isFocus by rememberFocusWindowState()

        LaunchedEffect(isPlaying, isFocus) {
            if (isPlaying && isFocus) {
                animationRecord.animateTo(
                    targetValue = 360f + lastDegree,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 15000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    )
                ) {
                    lastDegree = this.value
                }
            }
            else {
                animationRecord.snapTo(lastDegree)
                animationRecord.stop()
            }
        }

        LocalFileImage(
            source = music.path(app.modPath, ModResourceType.Record),
            contentScale = ContentScale.Crop,
            modifier = modifier.fastRotate(animationRecord)
        )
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
    override fun Content() {
        Theme.ThemeModeWrapper(true) {
            Box(
                modifier = Modifier.fillMaxSize().background(Theme.color.background),
                contentAlignment = Alignment.Center
            ) {
                LocalFileImage(
                    source = music.path(app.modPath, ModResourceType.Background),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blurSource(blurState).zIndex(1f)
                )

                Box(
                    modifier = Modifier.fillMaxSize().blurTarget(blurState, MusicBlurParameters).padding(LocalImmersivePadding.current).zIndex(2f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = Theme.size.cell1 * 1.5f).fillMaxSize().padding(Theme.padding.eValue5),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Theme.padding.v5)
                    ) {
                        Box(
                            modifier = Modifier.size(Theme.size.image2).shadow(Theme.shape.circle, Theme.shadow.v3),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(res = Res.drawable.img_music_record, modifier = Modifier.fillMaxSize().zIndex(1f))
                            MusicCover(modifier = Modifier.fillMaxSize(fraction = 0.641f).fastClipCircle().border(
                                width = Theme.border.v10,
                                color = Theme.color.outline,
                                shape = Theme.shape.circle
                            ).zIndex(2f))
                        }

                        SimpleClipText(text = music.name, color = Theme.color.primary, style = Theme.typography.v5.bold, modifier = Modifier.padding(Theme.padding.value9))

                        MusicProgressLayout(modifier = Modifier.padding(horizontal = Theme.padding.h).fillMaxWidth())

                        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            engine.LyricsCanvas(config = app.config.lyricsEngineConfig, host = engineHost)
                        }
                    }
                }
            }
        }
    }
}
