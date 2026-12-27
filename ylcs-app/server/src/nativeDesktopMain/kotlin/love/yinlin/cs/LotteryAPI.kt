package love.yinlin.cs

import io.github.smyrgeorge.sqlx4k.QueryExecutor
import kotlinx.serialization.json.JsonObject
import love.yinlin.cs.service.throwExecuteSQL
import love.yinlin.cs.service.throwInsertSQLDuplicateKey
import love.yinlin.cs.service.throwInsertSQLGeneratedKey
import love.yinlin.cs.service.throwQuerySQL
import love.yinlin.cs.service.throwQuerySQLSingle
import love.yinlin.cs.service.values
import love.yinlin.data.rachel.lottery.LotteryDetail
import love.yinlin.data.rachel.lottery.LotteryFinalization
import love.yinlin.data.rachel.lottery.LotteryPublished
import love.yinlin.data.rachel.lottery.LotteryRules
import love.yinlin.data.rachel.lottery.LotteryState
import love.yinlin.data.rachel.lottery.LotteryProof
import love.yinlin.data.rachel.profile.UserPrivilege
import love.yinlin.enums.enum
import love.yinlin.foundation.cryptography.SecureEntropy
import love.yinlin.serialization.Int
import love.yinlin.serialization.Long
import love.yinlin.serialization.Object
import love.yinlin.serialization.String
import love.yinlin.serialization.to
import love.yinlin.serialization.toJsonString
import love.yinlin.time.Clock

private suspend fun <T> ServerScope.lotteryAdmin(token: String, block: suspend QueryExecutor.(Int) -> T): T {
    val uid = AN.throwExpireToken(token)
    return mysqlService.throwTransaction { transaction ->
        val user = transaction.throwQuerySQLSingle("SELECT privilege FROM user WHERE uid = ? FOR SHARE", uid)
        if (!UserPrivilege.vipAccount(user["privilege"].Int)) throw FailureException("没有抽奖管理权限")
        transaction.block(uid)
    }
}

private suspend fun QueryExecutor.lotteryRow(id: Long, exclusive: Boolean = false): JsonObject {
    val lock = if (exclusive) "FOR UPDATE" else "FOR SHARE"
    return throwQuerySQL("SELECT * FROM lottery WHERE id = ? $lock", id).singleOrNull()?.Object
        ?: throw FailureException("抽奖活动不存在")
}

private suspend fun QueryExecutor.lotteryParticipants(id: Long): List<Int> =
    throwQuerySQL("SELECT uid FROM lottery_entry WHERE lottery_id = ? ORDER BY uid", id).map { it.Object["uid"].Int }

private fun JsonObject.lotteryRules(): LotteryRules = LotteryRules(
    title = this["title"].String,
    description = this["description"].String,
    deadline = this["deadline"].Long,
    minLevel = this["min_level"].Int,
    minCoin = this["min_coin"].Int,
    prizes = this["prizes"]!!.to(),
)

private fun JsonObject.lotteryState(): LotteryState = enum(this["state"].String) { it.name }

private fun JsonObject.lotteryFinalization(state: LotteryState): LotteryFinalization = LotteryFinalization(
    state = state,
    closedAt = this["closed_at"].Long,
    privateSeed = this["private_seed"].String,
    sealedHash = this["sealed_hash"].String,
    sealedCount = this["sealed_count"].Int,
    winners = if (state == LotteryState.DRAWN) this["winners"]!!.to() else null,
)

private suspend fun ServerScope.finalizeLottery(token: String, id: Long, target: LotteryState): LotteryFinalization = lotteryAdmin(token) { uid ->
    val row = lotteryRow(id, exclusive = true)
    val state = row.lotteryState()
    if (state == target) return@lotteryAdmin row.lotteryFinalization(state)
    if (state != LotteryState.OPEN) throw FailureException("抽奖活动已结束")

    val closedAt = Clock.CurrentLong
    val participants = lotteryParticipants(id)
    val privateSeed = row["private_seed"].String
    val sealedHash = LotteryProof.sealedHash(id, row["commitment"].String, target, closedAt, participants)
    val winners = if (target == LotteryState.DRAWN) {
        if (row["algorithm"].Int != LotteryProof.VERSION) throw FailureException("不支持此抽奖算法")
        LotteryProof.draw(id, row.lotteryRules(), row["public_seed"].String, privateSeed, participants)
    }
    else null

    throwExecuteSQL("""
        UPDATE lottery SET state = ?, closed_at = ?, closed_by = ?, sealed_count = ?, sealed_hash = ?, winners = ?
        WHERE id = ?
    """, target.name, closedAt, uid, participants.size, sealedHash, winners?.toJsonString(), id)
    LotteryFinalization(target, closedAt, privateSeed, sealedHash, participants.size, winners)
}

fun ServerScope.lotteryAPI() {
    ApiLotteryList.response {
        val rows = mysqlService.throwQuerySQL("SELECT id, title, deadline, state FROM lottery ORDER BY deadline DESC, id DESC LIMIT 20")
        result(rows.to())
    }

    ApiLotteryDetail.response { id ->
        val detail = mysqlService.throwTransaction { transaction ->
            val row = transaction.lotteryRow(id)
            val participants = transaction.lotteryParticipants(id)
            val state = row.lotteryState()
            LotteryDetail(
                id = id,
                rules = row.lotteryRules(),
                createdAt = row["created_at"].Long,
                serverTime = Clock.CurrentLong,
                algorithm = row["algorithm"].Int,
                publicSeed = row["public_seed"].String,
                rulesHash = row["rules_hash"].String,
                commitment = row["commitment"].String,
                participants = participants,
                finalization = if (state == LotteryState.OPEN) null else row.lotteryFinalization(state),
            )
        }
        result(detail)
    }

    ApiLotteryPublish.response { token, rules ->
        val published = lotteryAdmin(token) { uid ->
            val now = Clock.CurrentLong
            if (!rules.isValid) throw FailureException("抽奖配置无效")
            if (rules.deadline <= now) throw FailureException("报名截止时间必须晚于当前时间")

            val publicSeed = SecureEntropy.bytes(LotteryProof.SEED_SIZE).toHexString()
            val privateSeed = SecureEntropy.bytes(LotteryProof.SEED_SIZE).toHexString()
            val rulesHash = LotteryProof.rulesHash(rules)
            val id = throwInsertSQLGeneratedKey("""
                INSERT INTO lottery (title, description, deadline, min_level, min_coin, prizes, created_by, created_at,
                    algorithm, public_seed, private_seed, rules_hash, commitment) ${values(13)}
            """, rules.title, rules.description, rules.deadline, rules.minLevel, rules.minCoin, rules.prizes.toJsonString(),
                uid, now, LotteryProof.VERSION, publicSeed, privateSeed, rulesHash, "")

            val commitment = LotteryProof.commitment(id, rulesHash, publicSeed, privateSeed)
            throwExecuteSQL("UPDATE lottery SET commitment = ? WHERE id = ?", commitment, id)
            LotteryPublished(id, commitment)
        }
        result(published)
    }

    ApiLotteryCancel.response { token, id -> result(finalizeLottery(token, id, LotteryState.CANCELLED)) }

    ApiLotteryDraw.response { token, id -> result(finalizeLottery(token, id, LotteryState.DRAWN)) }

    ApiLotteryJoin.response { token, id ->
        val uid = AN.throwExpireToken(token)
        mysqlService.throwTransaction { transaction ->
            val row = transaction.lotteryRow(id)
            val now = Clock.CurrentLong
            if (row.lotteryState() != LotteryState.OPEN) throw FailureException("抽奖活动已结束")
            if (now >= row["deadline"].Long) throw FailureException("抽奖报名已截止")
            val inserted = transaction.throwInsertSQLDuplicateKey(
                "INSERT INTO lottery_entry (lottery_id, uid, joined_at) VALUES (?, ?, ?)", id, uid, now,
            )
            if (!inserted) throw FailureException("你已参加本次抽奖")
        }
    }
}
