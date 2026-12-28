package love.yinlin.cs

import love.yinlin.cs.mysql.values
import love.yinlin.cs.mysql.MysqlExecutor
import love.yinlin.cs.APIConfig.coercePageNum
import love.yinlin.cs.game.lockGameAccounts
import love.yinlin.cs.game.manager
import love.yinlin.cs.sockets.LyricsSockets
import love.yinlin.cs.sockets.LyricsSocketsManager
import love.yinlin.data.rachel.game.GameConfig
import love.yinlin.data.rachel.game.GameDetails
import love.yinlin.data.rachel.game.GameDetailsWithName
import love.yinlin.data.rachel.game.GamePublicDetailsWithName
import love.yinlin.data.rachel.game.GameRank
import love.yinlin.data.rachel.game.GameRecord
import love.yinlin.data.rachel.game.GameRecordWithName
import love.yinlin.data.rachel.profile.UserPrivilege
import love.yinlin.exception.catchingError
import love.yinlin.lang.then
import love.yinlin.serialization.Array
import love.yinlin.serialization.Int
import love.yinlin.serialization.to
import love.yinlin.serialization.toJsonString
import love.yinlin.time.Clock

private suspend fun MysqlExecutor.lockGameDetails(gid: Int): GameDetails = queryOne<GameDetails>("""
    SELECT gid, uid, type, reward, num, cost, winner, info, question, answer, isCompleted
    FROM game
    WHERE gid = ? AND isDeleted = 0
    FOR UPDATE
""", [gid])

private fun GameDetails.checkPlayable(uid: Int) {
    if (this.uid == uid) throw FailureException("不能参与自己创建的游戏哦")
    if (isCompleted || winner.size >= num) throw FailureException("不能参与已经结算的游戏哦")
    if (uid in winner) throw FailureException("不能参与完成过的游戏哦")
}

fun ServerScope.gameAPI() {
    ApiGameCreateGame.response { token, (val title, val type, val reward, val num, val cost, val info, val question, val answer) ->
        checker { // 检查游戏奖励与名额
            NotEmpty check title
            True check GameConfig.checkReward(reward, num, cost)
        }

        val uid = AN.throwExpireToken(token)
        // 检查游戏数据配置
        catchingError { type.manager().check(info, question, answer) }?.then { failure("数据配置非法") }
        val actualCoin = (reward * GameConfig.rewardCostRatio).toInt()
        // 新增游戏行
        mysql.transaction {
            if (it.execute("UPDATE user SET coin = coin - ? WHERE uid = ? AND coin >= ?", [actualCoin, uid, actualCoin])) {
                val gid = it.insertGenerated("""
                    INSERT INTO game(uid, title, type, reward, num, cost, winner, info, question, answer) ${values(10)}
                """, [uid, title, type.ordinal, reward, num, cost,
                    "[]", info.toJsonString(), question.toJsonString(), answer.toJsonString()]).toInt()
                result(gid)
            }
            else failure("银币不足")
        }
    }

    ApiGameDeleteGame.response { token, gid ->
        checker {
            ID check gid
        }

        val uid = AN.throwExpireToken(token)
        mysql.transaction { transaction ->
            val game = transaction.queryOneJson("SELECT uid, reward, num, winner FROM game WHERE gid = ? AND isDeleted = 0 FOR UPDATE", [gid])
            val userUid = game["uid"].Int
            if (userUid != uid) {
                transaction.lockGameAccounts(uid, userUid)
                if (transaction.queryJson("""
                    SELECT 1 FROM user WHERE uid = ? AND (privilege & ${UserPrivilege.VIP_TOPIC}) != 0
                """, [uid]).isEmpty()) failure("无权限")
            }
            val reward = game["reward"].Int
            val useReward = reward / game["num"].Int * game["winner"].Array.size
            val remainReward = reward - useReward
            transaction.executeAffect("UPDATE game SET isDeleted = 1 WHERE gid = ?", [gid])
            if (remainReward in 1 .. reward) {
                transaction.executeAffect("UPDATE user SET coin = coin + ? WHERE uid = ?", [remainReward, userUid])
            }
        }
    }

    ApiGameGetGames.response { type, gid, num ->
        val games = mysql.query<GamePublicDetailsWithName>("""
            SELECT game.gid, user.name, game.ts, game.title, game.type, game.reward, game.num, game.cost, game.info,
                IFNULL((
                    SELECT JSON_ARRAYAGG(COALESCE(u.name, 'Unknown'))
                    FROM JSON_TABLE(game.winner, '$[*]' COLUMNS (uid INT PATH '$')) AS jt
                    LEFT JOIN user AS u ON jt.uid = u.uid
                ), JSON_ARRAY()) AS winner
            FROM game
            LEFT JOIN user ON game.uid = user.uid
            WHERE game.gid < ? AND game.type = ? AND game.isDeleted = 0 AND game.isCompleted = 0
            ORDER BY game.gid DESC
            LIMIT ?
        """, [gid, type.ordinal, num.coercePageNum])
        result(games)
    }

    ApiGameGetUserGames.response { token, gid, isCompleted, num ->
        val uid = AN.throwExpireToken(token)
        val games = mysql.query<GameDetailsWithName>("""
            SELECT gid, ts, title, type, reward, num, cost, info, question, answer, isCompleted,
                IFNULL((
                    SELECT JSON_ARRAYAGG(COALESCE(u.name, 'Unknown'))
                    FROM JSON_TABLE(game.winner, '$[*]' COLUMNS (uid INT PATH '$')) AS jt
                    LEFT JOIN user u ON jt.uid = u.uid
                ), JSON_ARRAY()) AS winner
            FROM game
            WHERE uid = ? AND isDeleted = 0 AND ${
            if (isCompleted) "isCompleted = 1 AND gid < ?"
            else "((isCompleted = 0 AND gid < ?) OR isCompleted = 1)"
        }
            ORDER BY isCompleted, gid DESC
            LIMIT ?
        """, [uid, gid, num.coercePageNum])
        result(games)
    }

    ApiGameGetUserGameRecords.response { token, rid, num ->
        val uid = AN.throwExpireToken(token)
        val records = mysql.query<GameRecordWithName>("""
            SELECT record.rid, record.gid, record.ts, user.name, game.title, game.type, record.answer, record.result
            FROM game_record AS record
            LEFT JOIN game ON record.gid = game.gid
            LEFT JOIN user ON game.uid = user.uid
            WHERE record.uid = ? AND record.rid < ? AND game.isDeleted = 0
            ORDER BY record.rid DESC
            LIMIT ?
        """, [uid, rid, num.coercePageNum])
        result(records)
    }

    ApiGameGetGameRank.response { game ->
        val ranks = mysql.query<GameRank>("""
            SELECT uid, name, cnt
            FROM game_rank
            WHERE type = ?
            ORDER BY r
            LIMIT 10
        """, [game.ordinal])
        result(ranks)
    }

    ApiGamePreflightGame.response { token, gid ->
        checker {
            ID check gid
        }

        val uid = AN.throwExpireToken(token)
        val preflight = mysql.transaction { transaction ->
            val details = transaction.lockGameDetails(gid)
            details.checkPlayable(uid)
            details.type.manager().preflight(transaction, uid, details).copy(info = details.info, question = details.question)
        }
        result(preflight)
    }

    ApiGameVerifyGame.response { token, gid, rid, answer ->
        checker {
            ID check [gid, rid]
        }

        val uid = AN.throwExpireToken(token)
        val submittedAt = Clock.CurrentLong
        val verification = mysql.transaction { transaction ->
            val details = transaction.lockGameDetails(gid)
            val record = transaction.queryOneJson("""
                SELECT rid, gid, uid, ts, answer, result
                FROM game_record
                WHERE rid = ? AND gid = ? AND uid = ?
                FOR UPDATE
            """, [rid, gid, uid]).to<GameRecord>()
            details.checkPlayable(uid)
            details.type.manager().verify(transaction, uid, details, record, answer, submittedAt)
        }
        result(verification)
    }

    LyricsSockets.connect { LyricsSocketsManager(mysql, AN, logger, it) }
}
