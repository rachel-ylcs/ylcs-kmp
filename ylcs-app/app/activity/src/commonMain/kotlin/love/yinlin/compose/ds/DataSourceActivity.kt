package love.yinlin.compose.ds

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import kotlinx.datetime.minus
import love.yinlin.app
import love.yinlin.cs.*
import love.yinlin.data.activity.NearestActivity
import love.yinlin.data.rachel.activity.Activity
import love.yinlin.extension.findAssign
import love.yinlin.extension.findModify
import love.yinlin.extension.replaceAll
import love.yinlin.fs.File
import love.yinlin.time.Clock
import love.yinlin.time.StandardFormatter
import love.yinlin.time.Today

@Stable
object DataSourceActivity {
    // 活动
    val activities: List<Activity> field = mutableStateListOf<Activity>()

    val nearestActivity: NearestActivity by derivedStateOf {
        val today = Clock.Today
        var nearestFuture: NearestActivity.Item? = null
        var nearestPast: NearestActivity.Item? = null

        for (activity in activities) {
            val date = activity.ts?.let(StandardFormatter.Date::parse) ?: continue
            val title = activity.shortTitle ?: activity.title ?: "未知活动"

            if (date >= today) {
                if (nearestFuture == null || date < nearestFuture.date) {
                    nearestFuture = NearestActivity.Item(activity, date, (date - today).days, title)
                }
            }
            else {
                if (nearestPast == null || date > nearestPast.date) {
                    nearestPast = NearestActivity.Item(activity, date, (today - date).days, title)
                }
            }
        }

        NearestActivity(nearestFuture, nearestPast)
    }

    // 当前展示活动
    val activityEvents by derivedStateOf {
        activities.asSequence().mapNotNull { (val ts, val shortTitle, val title) ->
            val date = ts?.let(StandardFormatter.Date::parse)
            val actualTitle = shortTitle ?: title
            if (date != null && actualTitle != null) date.toEpochDays() to actualTitle else null
        }.toMap()
    }

    suspend fun requestNewActivity(token: String) {
        ApiActivityGetActivities.request(token.ifEmpty { null }) {
            activities.replaceAll(it.sorted())
        }
    }

    suspend fun deleteActivity(aid: Int): Throwable? {
        return ApiActivityDeleteActivity.request(app.config.userToken, aid) {
            activities.findModify(predicate = { it.aid == aid }) { this -= it }
        }
    }

    suspend fun updateActivity(aid: Int, newActivity: Activity, block: (Activity) -> Activity): Throwable? {
        return ApiActivityUpdateActivityInfo.request(app.config.userToken, newActivity) {
            activities.findAssign(predicate = { it.aid == aid }, block)
        }
    }

    suspend fun updateActivityPhoto(aid: Int, key: String, path: File, block: (String, Activity) -> Activity): Throwable? {
        return ApiActivityUpdateActivityPhoto.request(app.config.userToken, aid, key, apiFile(path)) { newPic ->
            activities.findAssign(predicate = { it.aid == aid }) {
                block(newPic, it)
            }
        }
    }

    suspend fun deleteActivityPhoto(aid: Int, key: String, block: (Activity) -> Activity): Throwable? {
        return ApiActivityDeleteActivityPhoto.request(app.config.userToken, aid, key) {
            activities.findAssign(predicate = { it.aid == aid }, block)
        }
    }

    suspend fun addActivityPhotos(aid: Int, key: String, files: List<File>, block: (List<String>, Activity) -> Activity): Throwable? {
        return ApiActivityAddActivityPhotos.request(app.config.userToken, aid, key, apiFile(files)!!) { newPics ->
            activities.findAssign(predicate = { it.aid == aid }) {
                block(newPics, it)
            }
        }
    }

    suspend fun updateActivityPhotos(aid: Int, key: String, index: Int, path: File, block: (String, Activity) -> Activity): Throwable? {
        return ApiActivityUpdateActivityPhotos.request(app.config.userToken, aid, key, index, apiFile(path)) { newPic ->
            activities.findAssign(predicate = { it.aid == aid }) {
                block(newPic, it)
            }
        }
    }

    suspend fun deleteActivityPhotos(aid: Int, key: String, index: Int, block: (Activity) -> Activity): Throwable? {
        return ApiActivityDeleteActivityPhotos.request(app.config.userToken, aid, key, index) {
            activities.findAssign(predicate = { it.aid == aid }, block)
        }
    }

    suspend fun addActivity(hide: Boolean): Result<Int> {
        val token = app.config.userToken
        val result = ApiActivityAddActivity.request(token, hide).map { it.o1 }
        if (result.isSuccess) requestNewActivity(token)
        return result
    }
}
