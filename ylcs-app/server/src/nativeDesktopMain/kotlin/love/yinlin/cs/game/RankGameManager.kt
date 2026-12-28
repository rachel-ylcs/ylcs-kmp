package love.yinlin.cs.game

import love.yinlin.cs.mysql.MysqlExecutor
import kotlinx.serialization.json.JsonElement
import love.yinlin.cs.FailureException
import love.yinlin.cs.mysql.values
import love.yinlin.data.rachel.game.GameDetails
import love.yinlin.data.rachel.game.GameRecord
import love.yinlin.data.rachel.game.GameResult
import love.yinlin.data.rachel.game.PreflightResult
import love.yinlin.data.rachel.game.RankConfig
import love.yinlin.serialization.toJsonString

// 排位
abstract class RankGameManager : GameManager() {
    override val config: RankConfig = RankConfig

    override suspend fun preflight(transaction: MysqlExecutor, uid: Int, details: GameDetails): PreflightResult {
        // 消费银币
        if (!transaction.consumeCoin(uid, details)) throw FailureException("没有足够的银币参与")
        // 插入游戏记录
        val rid = transaction.insertGenerated("INSERT INTO game_record(gid, uid) ${values(2)}", [details.gid, uid]).toLong()
        return PreflightResult(rid)
    }

    override suspend fun MysqlExecutor.updateRecord(record: GameRecord, answer: JsonElement, result: GameResult) {
        executeAffect("""
            UPDATE game_record
            SET answer = ?, result = ? , ts = CURRENT_TIMESTAMP
            WHERE rid = ?
        """, [answer.toJsonString(), result.toJsonString(), record.rid])
    }
}
