package love.yinlin.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.util.fastCoerceAtLeast
import kotlinx.io.readByteArray
import love.yinlin.app
import love.yinlin.compose.Colors
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.bold
import love.yinlin.compose.graphics.ImageQuality
import love.yinlin.compose.ds.DataSourceActivity
import love.yinlin.compose.state.mutableRefStateOf
import love.yinlin.compose.graphics.PlatformImage
import love.yinlin.compose.graphics.crop
import love.yinlin.compose.graphics.decode
import love.yinlin.compose.graphics.encode
import love.yinlin.compose.graphics.thumbnail
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.collection.TagView
import love.yinlin.compose.ui.container.AdderBox
import love.yinlin.compose.ui.container.ReplaceableBox
import love.yinlin.compose.ui.floating.DialogCrop
import love.yinlin.compose.ui.floating.DialogInput
import love.yinlin.compose.ui.floating.DialogPairInput
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.image.Icon
import love.yinlin.compose.ui.image.LoadingIcon
import love.yinlin.compose.ui.image.WebImage
import love.yinlin.compose.ui.text.DateInput
import love.yinlin.compose.ui.text.DateInputState
import love.yinlin.compose.ui.text.Input
import love.yinlin.compose.ui.text.InputDecoration
import love.yinlin.compose.ui.text.InputState
import love.yinlin.compose.ui.text.SimpleEllipsisText
import love.yinlin.compose.ui.text.Text
import love.yinlin.cs.*
import love.yinlin.data.rachel.activity.Activity
import love.yinlin.data.rachel.activity.ActivityLink
import love.yinlin.data.rachel.activity.ActivityPrice
import love.yinlin.foundation.fs.File
import love.yinlin.lang.then
import love.yinlin.serialization.Array
import love.yinlin.serialization.ArrayEmpty
import love.yinlin.serialization.Object
import love.yinlin.serialization.json
import love.yinlin.serialization.to
import love.yinlin.serialization.toJson
import love.yinlin.time.Clock
import love.yinlin.time.StandardFormatter
import love.yinlin.time.TodayString
import love.yinlin.compose.image.standard.FileImageInput

@Stable
class ScreenModifyActivity(private val aid: Int) : Screen() {
    private val activity: Activity by derivedStateOf { DataSourceActivity.activities.find { it.aid == aid }!! }

    // 活动信息状态
    private val shortTitle = InputState(initText = activity.shortTitle ?: "", maxLength = 5, imeAction = ImeAction.Next)
    private val fullTitle = InputState(initText = activity.title ?: "", maxLength = 32, imeAction = ImeAction.Next)
    private val date = DateInputState(initValue = activity.ts?.let(StandardFormatter.Date::parse))
    private val timeInfo = InputState(initText = activity.tsInfo ?: "", maxLength = 128, imeAction = ImeAction.Next)
    private val location = InputState(initText = activity.location ?: "", maxLength = 32, imeAction = ImeAction.Next)
    private val content = InputState(initText = activity.content ?: "", maxLength = 512, maxLines = 5)
    private val price = activity.price.toMutableStateList()
    private val saleTime = activity.saleTime.toMutableStateList()
    private val lineup = activity.lineup.toMutableStateList()
    private val playlist = activity.playlist.toMutableStateList()
    private val showstart = InputState(initText = activity.link.showstart ?: "", maxLength = 1024, imeAction = ImeAction.Next)
    private val damai = InputState(initText = activity.link.damai ?: "", maxLength = 16, imeAction = ImeAction.Next)
    private val maoyan = InputState(initText = activity.link.maoyan ?: "", maxLength = 16, imeAction = ImeAction.Next)
    private val link = InputState(initText = activity.link.link ?: "", maxLength = 256, imeAction = ImeAction.Next)
    private val qqGroupPhone = InputState(initText = activity.link.qqGroupPhone ?: "", maxLength = 16, imeAction = ImeAction.Next)
    private val qqGroupLink = InputState(initText = activity.link.qqGroupLink ?: "", maxLength = 128, imeAction = ImeAction.Next)
    private var hide: Boolean by mutableStateOf(activity.hide)
    private var photo by mutableRefStateOf(activity.photo)

    private suspend fun updateActivity() {
        val ts = date.value?.let(StandardFormatter.Date::format)
        val tsInfo = timeInfo.text
        val location = location.text
        val shortTitle = shortTitle.text
        val fullTitle = fullTitle.text
        val content = content.text
        val link = ActivityLink(
            showstart = showstart.text,
            damai = damai.text,
            maoyan = maoyan.text,
            link = link.text,
            qqGroupPhone = qqGroupPhone.text,
            qqGroupLink = qqGroupLink.text,
        )
        val newActivity = Activity(
            aid = aid,
            ts = ts,
            tsInfo = tsInfo,
            location = location,
            shortTitle = shortTitle,
            title = fullTitle,
            content = content,
            price = price,
            saleTime = saleTime,
            lineup = lineup,
            link = link,
            playlist = playlist,
            hide = hide
        )
        DataSourceActivity.updateActivity(aid, newActivity) { oldActivity ->
            oldActivity.copy(
                ts = ts,
                tsInfo = tsInfo,
                location = location,
                shortTitle = shortTitle,
                title = fullTitle,
                content = content,
                price = price,
                saleTime = saleTime,
                lineup = lineup,
                link = link,
                playlist = playlist,
                hide = hide
            )
        }.errorTipOrPop()
    }

    private suspend fun updatePhoto(key: String, path: File) {
        slot.loading.open(content = "正在上传...") {
            DataSourceActivity.updateActivityPhoto(aid, key, path) { newPic, oldActivity ->
                photo = photo.toJson().Object.toMutableMap().let { map ->
                    map[key] = newPic.json
                    map.toJson().to()
                }
                oldActivity.copy(photo = photo)
            }.errorTip
        }
    }

    private suspend fun deletePhoto(key: String) {
        slot.loading.open(content = "正在删除...") {
            DataSourceActivity.deleteActivityPhoto(aid, key) {
                photo = photo.toJson().Object.toMutableMap().let { map ->
                    map.remove(key)
                    map.toJson().to()
                }
                it.copy(photo = photo)
            }.errorTip
        }
    }

    private suspend fun addPhotos(key: String, files: List<File>) {
        slot.loading.open(content = "正在上传...") {
            DataSourceActivity.addActivityPhotos(aid, key, files) { newPics, oldActivity ->
                photo = photo.toJson().Object.toMutableMap().let { map ->
                    map[key] = map[key].ArrayEmpty.toMutableList().also { list ->
                        list += newPics.map { it.json }
                    }.toJson()
                    map.toJson().to()
                }
                oldActivity.copy(photo = photo)
            }.errorTip
        }
    }

    private suspend fun updatePhotos(key: String, index: Int) {
        app.picker.pickPicture()?.use { source ->
            app.createTempFile { sink ->
                val image = PlatformImage.decode(source.readByteArray())!!
                image.thumbnail()
                sink.write(image.encode(quality = ImageQuality.High)!!)
                true
            }
        }?.then { path ->
            slot.loading.open("正在更新...") {
                DataSourceActivity.updateActivityPhotos(aid, key, index, path) { newPic, oldActivity ->
                    photo = photo.toJson().Object.toMutableMap().let { map ->
                        map[key] = map[key].Array.toMutableList().also { list ->
                            list[index] = newPic.json
                        }.toJson()
                        map.toJson().to()
                    }
                    oldActivity.copy(photo = photo)
                }.errorTip
            }
        }
    }

    private suspend fun deletePhotos(key: String, index: Int) {
        slot.loading.open(content = "正在删除...") {
            DataSourceActivity.deleteActivityPhotos(aid, key, index) { oldActivity ->
                photo = photo.toJson().Object.toMutableMap().let { map ->
                    map[key] = map[key].Array.toMutableList().also { list ->
                        list.removeAt(index)
                    }.toJson()
                    map.toJson().to()
                }
                oldActivity.copy(photo = photo)
            }.errorTip
        }
    }

    suspend fun pickPicture(onPicAdd: suspend (File) -> Unit) {
        val file = app.picker.pickPicture()?.use { source ->
            app.createTempFile { sink -> source.transferTo(sink) > 0L }
        }
        if (file != null) {
            cropDialog.open(source = ImageSource(FileImageInput(file)), aspectRatio = 2f)?.then { region ->
                app.createTempFile { sink ->
                    val image = PlatformImage.decode(file.readByteArray()!!)!!
                    image.crop(region)
                    image.thumbnail()
                    sink.write(image.encode(quality = ImageQuality.High)!!)
                    true
                }?.then { onPicAdd(it) }
            }
        }
    }

    suspend fun pickPictures(currentSize: Int, onPicsAdd: suspend (List<File>) -> Unit) {
        app.picker.pickPicture((9 - currentSize).fastCoerceAtLeast(1))?.use { sources ->
            val path: MutableList<File> = []
            for (source in sources) {
                app.createTempFile { sink ->
                    val image = PlatformImage.decode(source.readByteArray())!!
                    image.thumbnail()
                    sink.write(image.encode(quality = ImageQuality.High)!!)
                    true
                }?.then { path += it }
            }
            if (path.isNotEmpty()) onPicsAdd(path)
        }
    }

    override val title: String = "修改活动"

    @Composable
    override fun RowScope.RightActions() {
        Icon(
            icon = if (hide) Icons.VisibilityOff else Icons.Visibility,
            color = if (hide) Colors.Orange4 else Colors.Green4,
            tip = if (hide) "已隐藏" else "已公开",
            onClick = { hide = !hide }
        )

        LoadingIcon(icon = Icons.Check, tip = "提交", onClick = {
            updateActivity()
        })
    }

    @Composable
    private fun AdderLayout(list: SnapshotStateList<String>, text: String, initText: () -> String) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Theme.padding.h),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SimpleEllipsisText(text = text, style = Theme.typography.v7.bold)
            Icon(icon = Icons.Add, onClick = {
                launch {
                    inputDialog.open(initText())?.then {
                        if (it in list) slot.tip.warning("$it 已存在")
                        else list += it
                    }
                }
            })
        }
        TagView(
            size = list.size,
            titleProvider = { list[it] },
            key = { list[it] },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Theme.padding.h),
            onClick = { index ->
                launch {
                    inputDialog.open(list[index])?.then { list[index] = it }
                }
            },
            onDelete = { list.removeAt(it) }
        )
    }

    @Composable
    override fun Content() {
        Column(modifier = Modifier
            .padding(LocalImmersivePadding.current)
            .fillMaxSize()
            .padding(Theme.padding.eValue)
            .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9),
        ) {
            Input(state = shortTitle, hint = "短活动名称(可空)", modifier = Modifier.fillMaxWidth(), trailing = InputDecoration.LengthViewer)
            Input(state = fullTitle, hint = "活动名称(可空)", modifier = Modifier.fillMaxWidth(), trailing = InputDecoration.LengthViewer)
            DateInput(state = date, hint = "活动日期(可空)", modifier = Modifier.fillMaxWidth())
            Input(state = timeInfo, hint = "活动时间补充信息(可空)", modifier = Modifier.fillMaxWidth(), trailing = InputDecoration.LengthViewer)
            Input(state = location, hint = "活动地点(可空)", modifier = Modifier.fillMaxWidth(), trailing = InputDecoration.LengthViewer)
            Input(state = content, hint = "活动内容(可空, 512字)", modifier = Modifier.fillMaxWidth())

            Text(
                text = "票价",
                style = Theme.typography.v7.bold,
                modifier = Modifier.padding(horizontal = Theme.padding.h)
            )
            AdderBox(
                maxNum = 16,
                items = price,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Theme.padding.h),
                onAdd = { price += ActivityPrice("票种", 0) },
                onReplace = { index, (val name, val value) ->
                    launch {
                        pairInputDialog.open(name, value.toString())?.then { [newName, newValue] ->
                            price[index] = ActivityPrice(newName, newValue.toIntOrNull() ?: 0)
                        }
                    }
                },
                onDelete = { index, _ -> price.removeAt(index) }
            ) { _, (val name, val value) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Theme.padding.v)
                ) {
                    SimpleEllipsisText(text = value.toString(), style = Theme.typography.v5.bold, color = Theme.color.primary)
                    SimpleEllipsisText(text = name)
                }
            }

            AdderLayout(list = saleTime, text = "开售时间") { Clock.TodayString }
            AdderLayout(list = lineup, text = "阵容艺人") { "" }
            AdderLayout(list = playlist, text = "歌单曲目") { "" }

            Input(state = showstart, hint = "秀动ID(可空)", modifier = Modifier.fillMaxWidth(), trailing = InputDecoration.LengthViewer)
            Input(state = damai, hint = "大麦ID(可空)", modifier = Modifier.fillMaxWidth(), trailing = InputDecoration.LengthViewer)
            Input(state = maoyan, hint = "猫眼ID(可空)", modifier = Modifier.fillMaxWidth(), trailing = InputDecoration.LengthViewer)
            Input(state = link, hint = "活动链接(可空)", modifier = Modifier.fillMaxWidth(), trailing = InputDecoration.LengthViewer)
            Input(state = qqGroupPhone, hint = "QQ群号(可空,仅手机端)", modifier = Modifier.fillMaxWidth(), trailing = InputDecoration.LengthViewer)
            Input(state = qqGroupLink, hint = "QQ群分享链接(可空,非手机端)", modifier = Modifier.fillMaxWidth(), trailing = InputDecoration.LengthViewer)

            Text(
                text = "轮播图(可空)",
                style = Theme.typography.v7.bold,
                modifier = Modifier.padding(horizontal = Theme.padding.h)
            )
            ReplaceableBox(
                value = photo.coverPath,
                onReplace = {
                    launch {
                        pickPicture { updatePhoto("cover", it) }
                    }
                },
                onDelete = {
                    launch { deletePhoto("cover") }
                }
            ) {
                WebImage(
                    source = it.url,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(2f)
                )
            }

            Text(
                text = "座位图(可空)",
                style = Theme.typography.v7.bold,
                modifier = Modifier.padding(horizontal = Theme.padding.h)
            )
            ReplaceableBox(
                value = photo.seatPath,
                onReplace = {
                    launch {
                        pickPicture { updatePhoto("seat", it) }
                    }
                },
                onDelete = {
                    launch { deletePhoto("seat") }
                }
            ) {
                WebImage(
                    source = it.url,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(2f)
                )
            }

            Text(
                text = "活动海报",
                style = Theme.typography.v7.bold,
                modifier = Modifier.padding(horizontal = Theme.padding.h)
            )
            AdderBox(
                maxNum = 9,
                items = photo.posters,
                key = { it },
                modifier = Modifier.fillMaxWidth(),
                onAdd = {
                    launch {
                        pickPictures(photo.posters.size) { addPhotos("posters", it) }
                    }
                },
                onReplace = { index, _ ->
                    launch { updatePhotos("posters", index) }
                },
                onDelete = { index, _ ->
                    launch { deletePhotos("posters", index) }
                }
            ) { _, item ->
                WebImage(
                    source = photo.posterPath(item).url,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    private val inputDialog = this land DialogInput(hint = "修改信息", maxLength = 64)
    private val pairInputDialog = this land DialogPairInput(hint1 = "票种名称", maxLength1 = 8, hint2 = "票种价格", maxLength2 = 5)
    private val cropDialog = this land DialogCrop()
}
