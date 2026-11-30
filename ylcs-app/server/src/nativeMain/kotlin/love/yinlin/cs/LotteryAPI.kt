package love.yinlin.cs

import io.github.smyrgeorge.sqlx4k.QueryExecutor
import kotlinx.serialization.json.JsonObject
import love.yinlin.cs.service.*
import love.yinlin.data.rachel.lottery.*
import love.yinlin.data.rachel.profile.UserPrivilege
import love.yinlin.extension.*
import love.yinlin.foundation.cryptography.XChaCha20
import love.yinlin.foundation.cryptography.SecureEntropy

// 显式选择公开字段，任何公开接口均不读取 encryptedSeed。
private const val lotteryColumns = """
    id, rules, state, algorithmVersion, rulesHash, commitment, createdAt, createdBy,
    sealedAt, sealedBy, drawnAt, drawnBy, cancelledAt, cancelledBy, cancelReason,
    participantCount, participantsHash, revealedSeed, winners
"""

private const val lotterySummaryColumns = """
    id, JSON_UNQUOTE(JSON_EXTRACT(rules, '$.title')) AS title, state,
    CAST(JSON_EXTRACT(rules, '$.joinDeadline') AS SIGNED) AS joinDeadline,
    CAST(JSON_EXTRACT(rules, '$.scheduledDrawAt') AS SIGNED) AS scheduledDrawAt, createdAt
"""

private fun lotteryCheck(condition: Boolean, message: String) {
    if (!condition) throw FailureException(message)
}

private fun JsonObject.lottery(): Lottery = makeObject {
    merge(this@lottery)
    "serverTime" with DateEx.CurrentLong
}.to()

private suspend fun QueryExecutor.lockLottery(id: Int, exclusive: Boolean = false): Lottery {
    lotteryCheck(id > 0, "无效的抽奖活动")
    val lock = if (exclusive) "FOR UPDATE" else "FOR SHARE"
    return (throwQuerySQL("SELECT $lotteryColumns FROM lottery WHERE id = ? $lock", id).firstOrNull()?.Object
        ?: throw FailureException("抽奖活动不存在")).lottery()
}

private suspend fun QueryExecutor.lotteryEntry(id: Int, uid: Int, current: Boolean = false): LotteryEntry? {
    val lock = if (current) "FOR SHARE" else ""
    return throwQuerySQL("SELECT uid, joinedAt FROM lottery_entry WHERE lotteryId = ? AND uid = ? $lock", id, uid).firstOrNull()?.to()
}

private suspend fun QueryExecutor.lotteryUids(id: Int): List<Int> =
    throwQuerySQL("SELECT uid FROM lottery_entry WHERE lotteryId = ? ORDER BY uid FOR SHARE", id).map { it.Object["uid"].Int }

private suspend fun <R> ServerScope.lotteryAdmin(token: String, exclusiveUser: Boolean = false, block: suspend QueryExecutor.(Int) -> R): R {
    val uid = AN.throwExpireToken(token)
    return mysql.throwTransaction { transaction ->
        val lock = if (exclusiveUser) "FOR UPDATE" else "FOR SHARE"
        val user = transaction.throwQuerySQLSingle("SELECT privilege FROM user WHERE uid = ? $lock", uid)
        lotteryCheck(UserPrivilege.vipLottery(user["privilege"].Int), "无抽奖管理权限")
        transaction.block(uid)
    }
}

// 沿用公共 XChaCha20 的随机 nonce 格式，开奖前用发布承诺验证解密值。
private fun ServerScope.lotteryCipher(): XChaCha20 {
    val key = engine.config["lottery"].ObjectNull?.get("seedKey").StringNull
    lotteryCheck(key != null && Regex("[0-9a-fA-F]{64}").matches(key), "抽奖种子密钥未配置")
    return XChaCha20(key!!.hexToByteArray())
}

fun ServerScope.lotteryAPI() {
    ApiLotteryList.response { state, beforeId, num ->
        lotteryCheck(beforeId > 0 && num in 1 .. 100, "分页参数无效")
        val rows = if (state == null) mysql.throwQuerySQL("SELECT $lotterySummaryColumns FROM lottery WHERE id < ? ORDER BY id DESC LIMIT ?", beforeId, num + 1)
        else mysql.throwQuerySQL("SELECT $lotterySummaryColumns FROM lottery WHERE state = ? AND id < ? ORDER BY id DESC LIMIT ?", state.name, beforeId, num + 1)
        val items = rows.take(num).map { it.to<LotterySummary>() }
        result(LotteryList(items, if (rows.size > num) items.last().id else null, DateEx.CurrentLong))
    }

    ApiLotteryDetail.response { lotteryId, token ->
        val uid = token?.let { AN.throwExpireToken(it) }
        val detail = mysql.throwTransaction { transaction ->
            val lottery = transaction.lockLottery(lotteryId)
            val count = lottery.participantCount ?: transaction.throwQuerySQLSingle("SELECT COUNT(*) AS total FROM lottery_entry WHERE lotteryId = ?", lotteryId)["total"].Long.toInt()
            LotteryDetail(lottery, uid?.let { transaction.lotteryEntry(lotteryId, it) }, count)
        }
        result(detail)
    }

    ApiLotteryJoin.response { token, lotteryId ->
        val uid = AN.throwExpireToken(token)
        val entry = mysql.throwTransaction { transaction ->
            val lottery = transaction.lockLottery(lotteryId)
            // 已报名请求优先返回原凭证，取消、截止、资产变化均不会改变历史报名。
            transaction.lotteryEntry(lotteryId, uid)?.let { return@throwTransaction it }
            val user = transaction.throwQuerySQLSingle("SELECT coin, exp, createTime FROM user WHERE uid = ? FOR SHARE", uid)
            val admissionError = when {
                lottery.state == LotteryState.CANCELLED -> "抽奖活动已取消"
                lottery.state != LotteryState.PUBLISHED || DateEx.CurrentLong >= lottery.rules.joinDeadline -> "报名已截止"
                else -> lottery.rules.eligibilityError(user["coin"].Int, user["exp"].Int, user["createTime"].String)
            }
            val joinedAt = DateEx.CurrentLong
            val error = admissionError ?: if (joinedAt >= lottery.rules.joinDeadline) "报名已截止" else null
            if (error != null) {
                // 另一请求可能已在本事务快照建立后提交报名；失败前再用当前读确认。
                transaction.lotteryEntry(lotteryId, uid, current = true)?.let { return@throwTransaction it }
                throw FailureException(error)
            }
            transaction.throwInsertSQLDuplicateKey("INSERT INTO lottery_entry(lotteryId, uid, joinedAt) VALUES(?, ?, ?)", lotteryId, uid, joinedAt)
            transaction.lotteryEntry(lotteryId, uid, current = true)!!
        }
        result(entry)
    }

    ApiLotteryPublish.response { token, request ->
        lotteryCheck(Regex("[A-Za-z0-9_-]{1,64}").matches(request.requestId), "发布请求号无效")
        val lottery = lotteryAdmin(token, exclusiveUser = true) { uid ->
            val previous = throwQuerySQL("SELECT $lotteryColumns FROM lottery WHERE createdBy = ? AND publishRequestId = ?", uid, request.requestId).firstOrNull()
            if (previous != null) return@lotteryAdmin previous.Object.lottery()
            LotteryProtocol.validationError(request.rules)?.let { throw FailureException(it) }
            val now = DateEx.CurrentLong
            lotteryCheck(request.rules.joinDeadline > now, "报名截止时间必须晚于当前时间")
            val seed = SecureEntropy.bytes(32)
            val encrypted = lotteryCipher().encode(seed).toHexString()
            val rulesHash = LotteryProtocol.rulesHash(request.rules)
            val id = throwInsertSQLGeneratedKey("""
                INSERT INTO lottery(createdBy, publishRequestId, rules, state, algorithmVersion, rulesHash, commitment, encryptedSeed, createdAt, winners)
                VALUES(?, ?, ?, 'PUBLISHED', ?, ?, '', ?, ?, JSON_ARRAY())
            """, uid, request.requestId, request.rules.toJsonString(), LotteryProtocol.VERSION, rulesHash, encrypted, now).toInt()
            val commitment = LotteryProtocol.commitment(id, rulesHash, seed.toHexString())
            throwExecuteSQL("UPDATE lottery SET commitment = ? WHERE id = ?", commitment, id)
            lockLottery(id)
        }
        result(lottery)
    }

    ApiLotterySeal.response { token, lotteryId ->
        val lottery = lotteryAdmin(token) { uid ->
            val current = lockLottery(lotteryId, exclusive = true)
            if (current.state == LotteryState.SEALED || current.state == LotteryState.DRAWN) return@lotteryAdmin current
            lotteryCheck(current.state == LotteryState.PUBLISHED, "抽奖活动已取消")
            lotteryCheck(DateEx.CurrentLong >= current.rules.joinDeadline, "报名尚未截止")
            val uids = lotteryUids(lotteryId)
            throwExecuteSQL("""
                UPDATE lottery SET state = 'SEALED', sealedAt = ?, sealedBy = ?, participantCount = ?, participantsHash = ? WHERE id = ?
            """, DateEx.CurrentLong, uid, uids.size, LotteryProtocol.participantsHash(uids), lotteryId)
            lockLottery(lotteryId)
        }
        result(lottery)
    }

    ApiLotteryDraw.response { token, lotteryId ->
        val lottery = lotteryAdmin(token) { uid ->
            val current = lockLottery(lotteryId, exclusive = true)
            if (current.state == LotteryState.DRAWN) return@lotteryAdmin current
            lotteryCheck(current.state == LotteryState.SEALED, "请先封存报名名单")
            lotteryCheck(current.algorithmVersion == LotteryProtocol.VERSION, "不支持的开奖协议版本")
            val encrypted = throwQuerySQLSingle("SELECT encryptedSeed FROM lottery WHERE id = ?", lotteryId)["encryptedSeed"].String
            val seed = lotteryCipher().decode(encrypted.hexToByteArray()).toHexString()
            lotteryCheck(current.rulesHash == LotteryProtocol.rulesHash(current.rules) && current.commitment == LotteryProtocol.commitment(lotteryId, current.rulesHash, seed), "种子或规则校验失败")
            val uids = lotteryUids(lotteryId)
            lotteryCheck(current.participantCount == uids.size && current.participantsHash == LotteryProtocol.participantsHash(uids), "封存名单校验失败")
            val winners = LotteryProtocol.draw(lotteryId, current.rules, seed, uids)
            throwExecuteSQL("""
                UPDATE lottery SET state = 'DRAWN', drawnAt = ?, drawnBy = ?, revealedSeed = ?, winners = ? WHERE id = ?
            """, DateEx.CurrentLong, uid, seed, winners.toJsonString(), lotteryId)
            lockLottery(lotteryId)
        }
        result(lottery)
    }

    ApiLotteryProof.response { lotteryId, afterUid, num ->
        lotteryCheck(afterUid >= 0 && num in 1 .. 100, "分页参数无效")
        val proof = mysql.throwTransaction { transaction ->
            val lottery = transaction.lockLottery(lotteryId)
            val rows = transaction.throwQuerySQL("""
                SELECT e.uid, u.name FROM lottery_entry AS e LEFT JOIN user AS u ON u.uid = e.uid
                WHERE e.lotteryId = ? AND e.uid > ? ORDER BY e.uid LIMIT ?
            """, lotteryId, afterUid, num + 1)
            val participants = rows.take(num).map { it.to<LotteryParticipant>() }
            LotteryProof(lottery, participants, if (rows.size > num) participants.last().uid else null)
        }
        result(proof)
    }

    ApiLotteryCancel.response { token, lotteryId, reason ->
        lotteryCheck(reason.isNotBlank() && reason.length <= 1000, "取消原因长度应为 1 至 1000")
        val lottery = lotteryAdmin(token) { uid ->
            val current = lockLottery(lotteryId, exclusive = true)
            if (current.state == LotteryState.CANCELLED) return@lotteryAdmin current
            lotteryCheck(current.state == LotteryState.PUBLISHED, "封存后不能取消")
            throwExecuteSQL("UPDATE lottery SET state = 'CANCELLED', cancelledAt = ?, cancelledBy = ?, cancelReason = ? WHERE id = ?", DateEx.CurrentLong, uid, reason, lotteryId)
            lockLottery(lotteryId)
        }
        result(lottery)
    }
}
