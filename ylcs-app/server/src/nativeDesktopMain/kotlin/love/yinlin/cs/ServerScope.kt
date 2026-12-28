package love.yinlin.cs

import love.yinlin.cs.mysql.MysqlClient
import love.yinlin.cs.mysql.MysqlExecutor
import love.yinlin.cs.redis.RedisClient
import love.yinlin.cs.service.MysqlService
import love.yinlin.cs.service.RedisService
import love.yinlin.cs.user.Authorization
import love.yinlin.data.rachel.mail.Mail
import love.yinlin.data.rachel.mail.MailEntry

class ServerScope(engine: ServerEngine) : APIScope(engine) {
    val callMap = buildCallBackMap<Mail.Filter, MailEntry, String, MysqlExecutor>()
    val mysqlService: MysqlService = MysqlService(this)
    val redisService: RedisService = RedisService(this)

    val mysql: MysqlClient get() = mysqlService.client
    val redis: RedisClient get() = redisService.client

    override val services: List<ServerService> = [mysqlService, redisService]

    val checker = ServerChecker()

    override fun api() {
        accountAPI()
        activityAPI()
        backupAPI()
        commonAPI()
        concertAPI()
        followsAPI()
        gameAPI()
        lotteryAPI()
        mailAPI()
        photoAPI()
        profileAPI()
        rhymeAPI()
        songAPI()
        topicAPI()
    }

    @Suppress("PropertyName")
    val AN = Authorization(redis)
}
