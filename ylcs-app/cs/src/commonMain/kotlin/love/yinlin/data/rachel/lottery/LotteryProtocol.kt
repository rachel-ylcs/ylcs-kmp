package love.yinlin.data.rachel.lottery

import love.yinlin.extension.DateEx
import love.yinlin.extension.catchingNull
import love.yinlin.foundation.cryptography.SHA2
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

/** v1：字段逐个编码为 BE32 字节长度 + UTF-8；整数使用无前导零的十进制，摘要使用小写 hex。 */
object LotteryProtocol {
    const val VERSION = 1
    private val hex256 = Regex("[0-9a-f]{64}")

    private fun hash(domain: String, fields: List<String>): String {
        val allFields: List<String> = ["ylcs-lottery-v1:$domain"]
        val bytes = (allFields + fields).map { it.encodeToByteArray() }
        val io = ByteArrayIO(bytes.sumOf { 4 + it.size })
        var offset = 0
        for (field in bytes) {
            io.writeInt(offset, field.size, Endian.BIG)
            offset += 4
            field.copyInto(io.bytes, offset)
            offset += field.size
        }
        return SHA2().encodeToHex(io.bytes)
    }

    fun rulesHash(rules: LotteryRules): String = hash("rules", buildList {
        add(rules.title)
        add(rules.description)
        add(rules.claimInstructions)
        add(rules.joinDeadline.toString())
        add(rules.scheduledDrawAt.toString())
        add(rules.minCoin.toString())
        add(rules.minLevel.toString())
        add(rules.accountCreatedBefore ?: "")
        add(rules.awards.size.toString())
        for (award in rules.awards) {
            add(award.name)
            add(award.description)
            add(award.count.toString())
        }
    })

    fun commitment(id: Int, rulesHash: String, seed: String): String {
        require(id > 0 && hex256.matches(rulesHash) && hex256.matches(seed))
        return hash("commitment", [id.toString(), rulesHash, seed])
    }

    fun participantsHash(uids: List<Int>): String {
        require(uids.all { it > 0 } && uids.toSet().size == uids.size)
        return hash("participants", buildList {
            add(uids.size.toString())
            addAll(uids.sorted().map { it.toString() })
        })
    }

    fun draw(id: Int, rules: LotteryRules, seed: String, uids: List<Int>): List<LotteryWinner> {
        require(id > 0 && hex256.matches(seed) && validationError(rules) == null)
        val rulesHash = rulesHash(rules)
        val poolHash = participantsHash(uids)
        val ranked = uids.map { uid ->
            uid to hash("rank", [id.toString(), rulesHash, poolHash, seed, uid.toString()])
        }.sortedWith(compareBy<Pair<Int, String>> { it.second }.thenBy { it.first })
        var index = 0
        return buildList {
            for (order in rules.awards.indices) {
                repeat(minOf(rules.awards[order].count, ranked.size - index)) {
                    add(LotteryWinner(ranked[index++].first, order))
                }
            }
        }
    }

    /** 需要完整 UID 名单；调用者还应核对此前保存的发布承诺与封存摘要。 */
    fun verify(lottery: Lottery, uids: List<Int>): Boolean = catchingNull {
        val seed = lottery.revealedSeed ?: return@catchingNull false
        lottery.state == LotteryState.DRAWN && lottery.algorithmVersion == VERSION &&
            lottery.rulesHash == rulesHash(lottery.rules) &&
            lottery.commitment == commitment(lottery.id, lottery.rulesHash, seed) &&
            lottery.participantCount == uids.size && lottery.participantsHash == participantsHash(uids) &&
            lottery.winners == draw(lottery.id, lottery.rules, seed, uids)
    } ?: false

    fun validationError(rules: LotteryRules): String? = when {
        rules.title.isBlank() || rules.title.length > 100 -> "标题长度应为 1 至 100"
        rules.description.length > 10000 || rules.claimInstructions.length > 2000 -> "活动说明过长"
        rules.joinDeadline <= 0 || rules.scheduledDrawAt < rules.joinDeadline -> "开奖提示时间不能早于报名截止时间"
        rules.minCoin < 0 || rules.minLevel !in 1 .. 25 -> "报名门槛无效"
        rules.accountCreatedBefore != null && (rules.accountCreatedBefore.length != 19 || DateEx.Formatter.standardDateTime.parse(rules.accountCreatedBefore) == null) -> "账号创建时间格式应为 yyyy-MM-dd HH:mm:ss"
        rules.awards.size !in 1 .. 20 -> "奖项数量应为 1 至 20"
        rules.awards.any { it.name.isBlank() || it.name.length > 100 || it.description.length > 2000 || it.count !in 1 .. 10000 } -> "奖项名称、说明或名额无效"
        rules.awards.sumOf { it.count.toLong() } > 10000 -> "总中奖名额不能超过 10000"
        else -> null
    }
}
