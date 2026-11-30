package love.yinlin.data.rachel.lottery

import love.yinlin.extension.parseJsonValue
import love.yinlin.extension.toJsonString
import love.yinlin.foundation.cryptography.XChaCha20
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestLotteryProtocol {
    private val rules = LotteryRules(
        title = "测试抽奖",
        description = "说明",
        claimInstructions = "联系管理员",
        joinDeadline = 1000,
        scheduledDrawAt = 2000,
        minCoin = 5,
        minLevel = 2,
        accountCreatedBefore = "2020-01-01 00:00:00",
        awards = [LotteryAward("一等奖", "礼品 A", 1), LotteryAward("二等奖", "礼品 B", 3)],
    )
    private val seed = "000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f"
    private val uids: List<Int> = [1, 2, 42, Int.MAX_VALUE]

    private fun snapshot(pool: List<Int> = uids): Lottery {
        val rulesHash = LotteryProtocol.rulesHash(rules)
        return Lottery(
            id = 7, rules = rules, state = LotteryState.DRAWN, algorithmVersion = 1,
            rulesHash = rulesHash, commitment = LotteryProtocol.commitment(7, rulesHash, seed),
            createdAt = 1, createdBy = 9, sealedAt = 1000, sealedBy = 9, drawnAt = 1001, drawnBy = 9,
            cancelledAt = null, cancelledBy = null, cancelReason = null,
            participantCount = pool.size, participantsHash = LotteryProtocol.participantsHash(pool), revealedSeed = seed,
            winners = LotteryProtocol.draw(7, rules, seed, pool), serverTime = 2000,
        )
    }

    @Test
    fun independentSha256Vectors() {
        // 独立 Python hashlib + struct.pack('>I', ...) 生成，覆盖中文 UTF-8 与最大 UID。
        val rulesHash = LotteryProtocol.rulesHash(rules)
        assertEquals("97c9631cdb349aa1af948d50d0bc3b42e1fa260f31f1bac975d500c88557977a", rulesHash)
        assertEquals("545c3855eed5927e639e022aa3038bac69afb95ef8c73155a6f4e12d00864528", LotteryProtocol.commitment(7, rulesHash, seed))
        assertEquals("9c8e80e6b51296588ee7bac243259575573cf73a474c6782eb39c5f4f5537ada", LotteryProtocol.participantsHash(uids))
        val expected: List<LotteryWinner> = [LotteryWinner(1, 0), LotteryWinner(Int.MAX_VALUE, 1), LotteryWinner(2, 1), LotteryWinner(42, 1)]
        assertEquals(expected, snapshot().winners)
    }

    @Test
    fun orderDoesNotAffectDrawAndEveryUidWinsAtMostOnce() {
        assertEquals(snapshot().winners, LotteryProtocol.draw(7, rules, seed, uids.reversed()))
        assertTrue(LotteryProtocol.verify(snapshot(), uids.reversed()))
        val many = (1 .. 100).toList()
        val winners = LotteryProtocol.draw(7, rules, seed, many)
        assertEquals(4, winners.size)
        assertEquals(winners.size, winners.map { it.uid }.toSet().size)
        assertTrue(winners.all { it.uid in many })
    }

    @Test
    fun emptyPoolAndUnfilledAwards() {
        assertTrue(snapshot([]).winners.isEmpty())
        assertTrue(LotteryProtocol.verify(snapshot([]), []))
        val winners = snapshot([1, 2]).winners
        assertEquals(2, winners.size)
        assertEquals([0, 1], winners.map { it.awardOrder })
    }

    @Test
    fun detectsTamperingAndIncompleteProof() {
        val lottery = snapshot()
        assertTrue(LotteryProtocol.verify(lottery, uids))
        assertFalse(LotteryProtocol.verify(lottery, uids.dropLast(1)))
        assertFalse(LotteryProtocol.verify(lottery, [1, 2, 42, 43]))
        assertFalse(LotteryProtocol.verify(lottery, [1, 1, 2, 42]))
        assertFalse(LotteryProtocol.verify(lottery.copy(id = 8), uids))
        assertFalse(LotteryProtocol.verify(lottery.copy(algorithmVersion = 2), uids))
        assertFalse(LotteryProtocol.verify(lottery.copy(rules = rules.copy(minCoin = 6)), uids))
        assertFalse(LotteryProtocol.verify(lottery.copy(revealedSeed = "ff".repeat(32)), uids))
        assertFalse(LotteryProtocol.verify(lottery.copy(revealedSeed = null), uids))
        assertFalse(LotteryProtocol.verify(lottery.copy(commitment = "00".repeat(32)), uids))
        assertFalse(LotteryProtocol.verify(lottery.copy(participantsHash = "00".repeat(32)), uids))
        assertFalse(LotteryProtocol.verify(lottery.copy(winners = lottery.winners.reversed()), uids))
        assertFalse(LotteryProtocol.verify(lottery.copy(winners = lottery.winners.dropLast(1)), uids))
        assertFalse(LotteryProtocol.verify(lottery.copy(state = LotteryState.SEALED), uids))
    }

    @Test
    fun rejectsInvalidPoolSeedAndRules() {
        assertFailsWith<IllegalArgumentException> { LotteryProtocol.participantsHash([1, 1]) }
        assertFailsWith<IllegalArgumentException> { LotteryProtocol.participantsHash([0]) }
        assertFailsWith<IllegalArgumentException> { LotteryProtocol.draw(7, rules, "broken", uids) }
        assertNull(LotteryProtocol.validationError(rules))
        assertNotNull(LotteryProtocol.validationError(rules.copy(minCoin = -1)))
        assertNotNull(LotteryProtocol.validationError(rules.copy(minLevel = 26)))
        assertNotNull(LotteryProtocol.validationError(rules.copy(accountCreatedBefore = "2025-02-30 00:00:00")))
        assertNotNull(LotteryProtocol.validationError(rules.copy(scheduledDrawAt = 999)))
        assertNotNull(LotteryProtocol.validationError(rules.copy(awards = [])))
        assertNotNull(LotteryProtocol.validationError(rules.copy(awards = [LotteryAward("奖品", "", 0)])))
        assertNotNull(LotteryProtocol.validationError(rules.copy(awards = [LotteryAward("奖品", "", 10001)])))
    }

    @Test
    fun wireRoundtripPreservesRulesAndVerification() {
        val lottery = snapshot()
        val restored = lottery.toJsonString().parseJsonValue<Lottery>()
        assertEquals(lottery, restored)
        assertTrue(LotteryProtocol.verify(restored, uids))
        val defaults = rules.copy(minCoin = 0, minLevel = 1, accountCreatedBefore = null)
        assertEquals(LotteryProtocol.rulesHash(defaults), LotteryProtocol.rulesHash(defaults.toJsonString().parseJsonValue<LotteryRules>()))
    }

    @Test
    fun encryptedSeedSurvivesCipherRecreation() {
        val key = ByteArray(32) { it.toByte() }
        val encrypted = XChaCha20(key).encode(seed.hexToByteArray()).toHexString()
        assertEquals(112, encrypted.length)
        assertNotEquals(encrypted, XChaCha20(key).encode(seed.hexToByteArray()).toHexString())
        val restoredSeed = XChaCha20(key.copyOf()).decode(encrypted.hexToByteArray()).toHexString()
        assertEquals(seed, restoredSeed)
        assertEquals(snapshot().commitment, LotteryProtocol.commitment(7, LotteryProtocol.rulesHash(rules), restoredSeed))
    }

    @Test
    fun allThreeAdmissionThresholdsAreInclusive() {
        assertNull(rules.eligibilityError(5, 5, "2020-01-01 00:00:00"))
        assertNull(rules.eligibilityError(6, 10, "2019-12-31 23:59:59"))
        assertEquals("银币未达到报名门槛", rules.eligibilityError(4, 5, "2020-01-01 00:00:00"))
        assertEquals("等级未达到报名门槛", rules.eligibilityError(5, 4, "2020-01-01 00:00:00"))
        assertEquals("账号创建时间未达到报名门槛", rules.eligibilityError(5, 5, "2020-01-01 00:00:01"))
        assertNull(rules.copy(accountCreatedBefore = null).eligibilityError(5, 5, "2026-01-01 00:00:00"))
    }

    @Test
    fun deadlineIsExclusiveAndOtherStatesNeverOpen() {
        val lottery = snapshot().copy(state = LotteryState.PUBLISHED)
        assertTrue(lottery.copy(serverTime = 999).joinOpen)
        assertFalse(lottery.copy(serverTime = 1000).joinOpen)
        assertFalse(lottery.copy(serverTime = 1001).joinOpen)
        for (state in LotteryState.entries.filter { it != LotteryState.PUBLISHED }) assertFalse(lottery.copy(state = state, serverTime = 1).joinOpen)
    }
}
