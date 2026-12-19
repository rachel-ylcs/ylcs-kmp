package love.yinlin.data.rachel.activity

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable
import love.yinlin.time.Clock
import love.yinlin.time.StandardFormatter
import love.yinlin.time.TodayNum

@Stable
@Serializable
data class Activity(
	val aid: Int, // [活动 ID]
	val ts: String? = null, // [活动时间]
	val tsInfo: String? = null, // [活动时间补充]
	val location: String? = null, // [活动地点]
	val shortTitle: String? = null, // [活动短标题]
	val title: String? = null, // [活动标题]
	val content: String? = null, // [活动内容]
	val price: List<ActivityPrice> = [], // [活动票价]
	val saleTime: List<String> = [], // [开售时间]
	val lineup: List<String> = [], // [演出阵容]
	val photo: ActivityPhoto = ActivityPhoto(), // [活动照片]
	val link: ActivityLink = ActivityLink(), // [活动链接]
	val playlist: List<String> = [], // [歌单]
	val hide: Boolean = false, // [私密活动]
) : Comparable<Activity> {
	override fun compareTo(other: Activity): Int {
		val today = Clock.TodayNum
		val day1 = (this.ts?.let(StandardFormatter.Date::parse)?.toEpochDays() ?: Long.MAX_VALUE) - today
		val day2 = (other.ts?.let(StandardFormatter.Date::parse)?.toEpochDays() ?: Long.MAX_VALUE) - today
		return if (day1 < 0L) {
			if (day2 < 0L) (day2 - day1).toInt() else 1
		}
		else {
			if (day2 < 0L) -1 else (day1 - day2).toInt()
		}
	}
}
