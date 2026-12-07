package love.yinlin.data.rachel.literal

import androidx.compose.runtime.Stable
import kotlinx.datetime.LocalDate
import love.yinlin.compose.Colors
import love.yinlin.compose.ui.icon.Icons

@Stable
internal object AppAbout {
     val updateInfo = AppUpdateInfo(
        platform = "全平台发布",
        title = "银临茶舍 网页版完整支持",
        force = false,
        maintenance = false,
        date = LocalDate(2026, 12, 1),
        groups = [
            AppUpdateRecordGroup(
                type = "特性",
                icon = Icons.RocketLaunch,
                color = Colors.Steel5,
                background = Colors.Steel2,
                records = [
                    "1. 网页版全功能支持（听歌+社区）",
                    "2. B站/抖音免登录关注用户及资讯详情",
                    "3. 工坊曲库动态歌词和音游上新100首",
                ]
            ),
            AppUpdateRecordGroup(
                type = "优化",
                icon = Icons.Speed,
                color = Colors.Pink4,
                background = Colors.Pink2,
                records = [
                    "1. 优化音乐页和资讯页UI界面",
                    "2. windows11端支持最大化停靠面板",
                    "3. iOS端返回键可以退回桌面",
                ]
            ),
            AppUpdateRecordGroup(
                type = "修复",
                icon = Icons.BugReport,
                color = Colors.Red4,
                background = Colors.Red2,
                records = [
                    "1. 修复电脑端最小化页面刷新的问题",
                    "2. 修复工坊搜索筛选异常的问题",
                ]
            )
        ]
    )

    val contributors = [
        AppContributorGroup("设计", Icons.Brush, Colors.Pink4, [
            AppContributor("方旖旎", 7),
            AppContributor("木棠", 1563),
            AppContributor("竹香满亭", 11),
            AppContributor("尘落", 89),
        ]),
        AppContributorGroup("运营", Icons.Store, Colors.Steel4, [
            AppContributor("思懿", 6),
            AppContributor("清逸", 74),
            AppContributor("青栀", 87),
        ]),
        AppContributorGroup("宣发", Icons.Campaign, Colors.Red4, [
            AppContributor("姜辞", 5),
            AppContributor("晨晨", 15),
        ]),
        AppContributorGroup("经办", Icons.LocalFireDepartment, Colors.Orange4, [
            AppContributor("寒山", 1),
            AppContributor("南溟", 3),
            AppContributor("韩非", 12),
            AppContributor("泸沽寻临", 8),
            AppContributor("名字不太喵", 18),
            AppContributor("圈圈临", 2),
        ]),
        AppContributorGroup("数据", Icons.Token, Colors.Purple4, [
            AppContributor("海屿悼词", 9),
            AppContributor("桑檀", 1768),
            AppContributor("黎耘", 1844),
            AppContributor("熔金", 856)
        ]),
        AppContributorGroup("开发", Icons.Code, Colors.Green4, [
            AppContributor("焦骨", 10),
            AppContributor("青尘", 1524),
            AppContributor("yingfeng", 14),
            AppContributor("双花", 429),
            AppContributor("桃花坞里桃花庵", 20),
            AppContributor("苏晚卿", 359),
        ]),
    ]
}
