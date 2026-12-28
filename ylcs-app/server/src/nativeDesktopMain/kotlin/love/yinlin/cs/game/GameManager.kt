package love.yinlin.cs.game

import love.yinlin.cs.mysql.MysqlExecutor
import kotlinx.serialization.json.JsonElement
import love.yinlin.data.rachel.game.*
import love.yinlin.serialization.toJsonString

internal fun Game.manager(): GameManager = when (this) {
    Game.AnswerQuestion -> AnswerQuestionManager()
    Game.BlockText -> BlockTextManager()
    Game.FlowersOrder -> FlowersOrderManager()
    Game.SearchAll -> SearchAllManager()
    Game.Pictionary -> PictionaryManager()
    Game.GuessLyrics, Game.Rhyme -> error("Unknown game: $this")
}

internal suspend fun MysqlExecutor.lockGameAccounts(uid1: Int, uid2: Int) {
    queryJson("SELECT uid FROM user WHERE uid = ? FOR UPDATE", [minOf(uid1, uid2)])
    queryJson("SELECT uid FROM user WHERE uid = ? FOR UPDATE", [maxOf(uid1, uid2)])
}

sealed class GameManager {
    open val config: GameConfig = GameConfig

    // 检查题目
    abstract suspend fun check(info: JsonElement, question: JsonElement, answer: JsonElement)

    // 消费银币
    suspend fun MysqlExecutor.consumeCoin(uid: Int, details: GameDetails): Boolean {
        val cost = details.cost
        if (cost > 0) {
            lockGameAccounts(uid, details.uid)
            if (execute("UPDATE user SET coin = coin - ?, exp = exp + 1 WHERE uid = ? AND coin >= ?", [cost, uid, cost])) {
                // 增加发起者银币
                executeAffect("UPDATE user SET coin = coin + ? WHERE uid = ?", [cost, details.uid])
            }
            else return false
        }
        return true
    }

    // 预检游戏
    abstract suspend fun preflight(transaction: MysqlExecutor, uid: Int, details: GameDetails): PreflightResult

    protected open fun checkSubmission(details: GameDetails, record: GameRecord) = Unit

    // 生成结果
    abstract suspend fun generateResult(details: GameDetails, record: GameRecord, userAnswer: JsonElement, submittedAt: Long): GameResult

    // 更新奖励
    suspend fun MysqlExecutor.updateReward(uid: Int, details: GameDetails, result: GameResult) {
        val perReward = details.reward / details.num
        if (result.isCompleted && perReward in 1 .. GameConfig.maxReward / details.num) {
            executeAffect("UPDATE user SET coin = coin + ? WHERE uid = ?", [perReward, uid])
        }
    }

    // 更新游戏记录
    abstract suspend fun MysqlExecutor.updateRecord(record: GameRecord, answer: JsonElement, result: GameResult)

    // 更新游戏排行榜
    suspend fun MysqlExecutor.updateRank(uid: Int, details: GameDetails, isCompleted: Boolean) {
        if (isCompleted && details.winner.size < details.num) {
            val newWinner = details.winner.plus(uid)
            val isGameCompleted = newWinner.size >= details.num
            executeAffect("""
                UPDATE game
                SET winner = ? , isCompleted = ?
                WHERE gid = ?
            """, [newWinner.toJsonString(), isGameCompleted, details.gid])
            if (isGameCompleted) executeAffect("UPDATE user SET exp = exp + ? WHERE uid = ?", [details.reward / 2, details.uid])
        }
    }

    // 验证游戏
    suspend fun verify(transaction: MysqlExecutor, uid: Int, details: GameDetails, record: GameRecord, userAnswer: JsonElement, submittedAt: Long): GameResult {
        checkSubmission(details, record)
        val result = generateResult(details, record, userAnswer, submittedAt)
        if (result.isCompleted && details.winner.size + 1 == details.num) transaction.lockGameAccounts(uid, details.uid)
        transaction.updateReward(uid, details, result)
        transaction.updateRecord(record, userAnswer, result)
        transaction.updateRank(uid, details, result.isCompleted)
        return result
    }
}
