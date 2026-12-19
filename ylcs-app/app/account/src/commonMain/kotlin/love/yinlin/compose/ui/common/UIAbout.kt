package love.yinlin.compose.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import love.yinlin.Local
import love.yinlin.compose.LocalColor
import love.yinlin.compose.LocalColorVariant
import love.yinlin.compose.Theme
import love.yinlin.compose.bold
import love.yinlin.compose.image.data.ImageOptions
import love.yinlin.compose.ui.container.Surface
import love.yinlin.compose.ui.container.ThemeContainer
import love.yinlin.compose.ui.image.Icon
import love.yinlin.compose.ui.image.WebImage
import love.yinlin.compose.ui.node.fastClipCircle
import love.yinlin.compose.ui.text.SelectionBox
import love.yinlin.compose.ui.text.SimpleEllipsisText
import love.yinlin.compose.ui.text.Text
import love.yinlin.cs.ServerRes
import love.yinlin.cs.url
import love.yinlin.data.rachel.literal.AppContributor
import love.yinlin.data.rachel.literal.AppContributorGroup
import love.yinlin.data.rachel.literal.AppUpdateInfo
import love.yinlin.extension.then
import love.yinlin.time.Clock
import love.yinlin.time.StandardFormatter
import love.yinlin.time.TodayNum

@Composable
internal fun ContributorLayout(
    contributors: List<AppContributorGroup>,
    modifier: Modifier = Modifier,
    onClick: (AppContributor) -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Theme.padding.v7),
    ) {
        for ((title, icon, color, names) in contributors) {
            key(title) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Theme.padding.h),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThemeContainer(color) {
                        Icon(icon = icon)
                        SimpleEllipsisText(text = title, style = Theme.typography.v6.bold)
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Theme.padding.h),
                    verticalArrangement = Arrangement.spacedBy(Theme.padding.v),
                    maxItemsInEachRow = 3
                ) {
                    for (contributor in names) {
                        key(contributor.uid) {
                            Box(
                                modifier = Modifier.fillMaxWidth(0.3f).clip(Theme.shape.v7).clickable { onClick(contributor) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier.padding(Theme.padding.eValue),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(Theme.padding.v9)
                                ) {
                                    WebImage(
                                        source = ServerRes.Users.User(contributor.uid).avatar.url,
                                        version = Clock.TodayNum.toString(),
                                        modifier = Modifier.size(Theme.size.image8),
                                        options = ImageOptions.Circular
                                    )
                                    SimpleEllipsisText(text = contributor.name)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun UpdateInfoLayout(updateInfo: AppUpdateInfo, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Theme.padding.v8),
    ) {
        SimpleEllipsisText(
            text = "${Local.info.name} ${Local.info.versionName} 更新日志",
            style = Theme.typography.v6.bold,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (updateInfo.force) BoxText(text = "强制更新", color = Theme.color.primary)
                if (updateInfo.maintenance) BoxText(text = "停服维护", color = Theme.color.secondary)
            }

            SimpleEllipsisText(
                text = remember { StandardFormatter.Date.format(updateInfo.date) ?: "" },
                color = LocalColorVariant.current
            )
        }

        Text(text = updateInfo.platform)
        updateInfo.title?.then { title ->
            Text(text = title, color = Theme.color.warning)
        }

        for ((type, icon, color, background, records) in updateInfo.groups) {
            key(type) {
                if (records.isNotEmpty()) {
                    Surface(modifier = Modifier.fillMaxWidth(), shape = Theme.shape.v5) {
                        Column(
                            modifier = Modifier.fillMaxWidth().background(background.copy(alpha = 0.2f)).padding(Theme.padding.value9),
                            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(Theme.padding.h),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ThemeContainer(color) {
                                    Icon(icon = icon)
                                    SimpleEllipsisText(text = type, style = Theme.typography.v6.bold)
                                }
                            }

                            for (record in records) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Theme.padding.h)
                                ) {
                                    Box(modifier = Modifier.offset(y = Theme.size.box4).size(Theme.size.box3).fastClipCircle().background(LocalColor.current))
                                    SelectionBox { Text(text = record) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
