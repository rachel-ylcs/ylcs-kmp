package love.yinlin.data.rachel.lottery

import love.yinlin.extension.catchingNull
import love.yinlin.foundation.cryptography.SHA2
import love.yinlin.io.ByteArrayIO

object LotteryProof {
    const val VERSION = 1
    const val SEED_SIZE = 32

    // v1 hashes UTF-8, with free-form text hex-encoded to keep separators unambiguous.
    fun rulesHash(rules: LotteryRules): String = SHA2().encodeToHex(buildString {
        append("lottery-v1/rules|")
        append(rules.title.encodeToByteArray().toHexString()).append('|')
        append(rules.description.encodeToByteArray().toHexString()).append('|')
        append(rules.deadline).append('|').append(rules.minLevel).append('|').append(rules.minCoin)
        for (prize in rules.prizes) {
            append('|').append(prize.name.encodeToByteArray().toHexString()).append('|').append(prize.count)
        }
    })

    fun commitment(id: Long, rulesHash: String, publicSeed: String, privateSeed: String): String =
        SHA2().encodeToHex("lottery-v1/commit|$id|$rulesHash|$publicSeed|$privateSeed")

    fun sealedHash(id: Long, commitment: String, state: LotteryState, closedAt: Long, participants: List<Int>): String =
        SHA2().encodeToHex(buildString {
            append("lottery-v1/seal|").append(id).append('|').append(commitment).append('|')
            append(state.name).append('|').append(closedAt)
            for (uid in participants) append('|').append(uid)
        })

    // Each counter hash supplies a uniform unsigned 32-bit sample. Rejecting the
    // incomplete final interval gives every index exactly the same probability.
    private class DrawRandom(private val seed: String) {
        private var counter = 0L
        private val sha = SHA2()

        fun nextIndex(bound: Int): Int {
            val domain = 1L shl UInt.SIZE_BITS
            val limit = domain - domain % bound
            while (true) {
                val sample = ByteArrayIO(sha.encode("$seed|${counter++}")).readUInt(0).toLong()
                if (sample < limit) return (sample % bound).toInt()
            }
        }

        fun shuffle(values: IntArray, count: Int) {
            for (index in 0 ..< minOf(count, values.lastIndex)) {
                val other = index + nextIndex(values.size - index)
                val value = values[index]
                values[index] = values[other]
                values[other] = value
            }
        }
    }

    fun draw(id: Long, rules: LotteryRules, publicSeed: String, privateSeed: String, participants: List<Int>): List<LotteryWinner> {
        val slots = IntArray(rules.prizes.sumOf { it.count })
        var start = 0
        rules.prizes.forEachIndexed { index, prize ->
            slots.fill(index, start, start + prize.count)
            start += prize.count
        }

        val users = participants.toIntArray()
        val count = minOf(users.size, slots.size)
        val pool = SHA2().encodeToHex(participants.joinToString(","))
        val context = "lottery-v1/draw|$id|${rulesHash(rules)}|$publicSeed|$privateSeed|$pool"
        DrawRandom("$context/users").shuffle(users, count)
        if (count < slots.size) DrawRandom("$context/slots").shuffle(slots, count)
        return List(count) { LotteryWinner(users[it], slots[it]) }
    }

    fun verify(detail: LotteryDetail, publishedCommitment: String = detail.commitment): Boolean {
        val final = detail.finalization ?: return false
        if (detail.algorithm != VERSION || !detail.rules.isValid || detail.commitment != publishedCommitment) return false
        if (!isSeed(detail.publicSeed) || !isSeed(final.privateSeed)) return false
        if (final.sealedCount != detail.participants.size || detail.participants.any { it <= 0 }) return false
        if ((1 ..< detail.participants.size).any { detail.participants[it - 1] >= detail.participants[it] }) return false
        if (detail.rulesHash != rulesHash(detail.rules)) return false
        if (detail.commitment != commitment(detail.id, detail.rulesHash, detail.publicSeed, final.privateSeed)) return false
        if (final.sealedHash != sealedHash(detail.id, detail.commitment, final.state, final.closedAt, detail.participants)) return false
        return when (final.state) {
            LotteryState.OPEN -> false
            LotteryState.CANCELLED -> final.winners == null
            LotteryState.DRAWN -> final.winners == draw(detail.id, detail.rules, detail.publicSeed, final.privateSeed, detail.participants)
        }
    }

    private fun isSeed(seed: String): Boolean = seed.length == SEED_SIZE * 2 && catchingNull { seed.hexToByteArray().toHexString() } == seed
}
