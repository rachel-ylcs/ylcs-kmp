package love.yinlin.cs.sockets

import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import love.yinlin.collection.replaceAll
import love.yinlin.concurrent.Mutex
import love.yinlin.coroutines.Coroutines
import love.yinlin.coroutines.cpuContext
import love.yinlin.cs.ServerLogger
import love.yinlin.cs.SocketsManager
import love.yinlin.cs.service.MysqlService
import love.yinlin.cs.service.values
import love.yinlin.cs.user.Authorization
import love.yinlin.data.rachel.game.Game
import love.yinlin.encoding.convert
import love.yinlin.serialization.String
import love.yinlin.serialization.parseJsonValue
import love.yinlin.serialization.toJsonString
import love.yinlin.lang.then
import love.yinlin.platform.native.resources.NativeResources
import love.yinlin.time.Clock
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

class LyricsSocketsManager(
    private val mysql: MysqlService,
    @Suppress("PrivatePropertyName") private val AN: Authorization,
    private val logger: ServerLogger,
    session: Any
) : SocketsManager(session) {
    companion object {
        internal val library: List<Lyrics> field = mutableListOf<Lyrics>()

        fun initLibrary(): Int {
            val lyricsGame = NativeResources.readBytes("data/lyrics_game.json")?.convert()?.parseJsonValue<List<Lyrics>>()
            require(lyricsGame != null) { "lyrics library load failed" }
            library.replaceAll(lyricsGame)
            return library.size
        }

        private val stateMutex = Mutex()
        private val players = mutableMapOf<Int, Player>()
        private val scope = CoroutineScope(SupervisorJob() + cpuContext)

        private val availablePlayers: List<LyricsSockets.PlayerInfo> get() = players.values.filter { it.room == null }.map { it.info }
    }

    @Serializable
    data class Lyrics(val q: String, val a: String)

    private class Player(
        val uid: Int,
        val name: String,
        val manager: LyricsSocketsManager,
        var room: Room? = null,
        var invitation: Invitation? = null
    ) {
        val info: LyricsSockets.PlayerInfo get() = LyricsSockets.PlayerInfo(uid, name)
    }

    private class Invitation(val target: Player, val timer: Job)

    private class Room(val info1: LyricsSockets.PlayerInfo, val info2: LyricsSockets.PlayerInfo) {
        private val lyrics = run {
            val set: MutableSet<Int> = []
            val random = Random(Clock.CurrentLong)
            for (i in library.size - LyricsSockets.QUESTION_COUNT until library.size) {
                val randomIndex = random.nextInt(i + 1)
                if (!set.add(randomIndex)) set.add(i)
            }
            set.map { library[it] }
        }

        var startTime: Long? = null
        var submitTime1: Long? = null
        var submitTime2: Long? = null
        val questions: List<Pair<String, Int>> = lyrics.map { (val q, val a) -> q to a.length }
        val answers: List<String> = lyrics.map { it.a }
        val answers1: MutableList<String?> = MutableList(LyricsSockets.QUESTION_COUNT) { null }
        val answers2: MutableList<String?> = MutableList(LyricsSockets.QUESTION_COUNT) { null }
    }

    private var currentPlayer: Player? = null

    // 状态锁内只入队，避免单个连接的发送阻塞整个大厅
    private fun send(data: LyricsSockets.SM) = sendOrCancel(data.toJsonString())

    private suspend fun onInviteTimer(player: Player) {
        delay(LyricsSockets.INVITE_TIME.milliseconds)
        val timer = currentCoroutineContext().job
        stateMutex.with {
            val invitation = player.invitation ?: return@with
            if (invitation.timer !== timer) return@with
            player.invitation = null
            if (player.room == null) player.manager.send(LyricsSockets.SM.RefuseInvitation(invitation.target.info))
        }
    }

    private suspend fun prepareGame(room: Room) {
        // 启动准备计时
        delay(LyricsSockets.PREPARE_TIME.milliseconds)
        stateMutex.with {
            if (room.submitTime1 != null && room.submitTime2 != null) return
            room.startTime = Clock.CurrentLong
            val questions = LyricsSockets.SM.GameStart(room.questions)
            val player1 = players[room.info1.uid]
            val player2 = players[room.info2.uid]
            if (player1 != null && player1.room === room) player1.manager.send(questions)
            if (player2 != null && player2.room === room) player2.manager.send(questions)
        }

        // 启动游戏计时
        delay(LyricsSockets.PLAYING_TIME.milliseconds)
        stateMutex.with {
            submitAnswers(room, room.info1.uid)
            submitAnswers(room, room.info2.uid)
        }
    }

    private fun submitAnswers(room: Room, uid: Int) {
        if (room.info1.uid == uid && room.submitTime1 == null) {
            room.submitTime1 = Clock.CurrentLong
            if (room.submitTime2 != null) endGame(room)
        }
        else if (room.info2.uid == uid && room.submitTime2 == null) {
            room.submitTime2 = Clock.CurrentLong
            if (room.submitTime1 != null) endGame(room)
        }
    }

    private fun endGame(room: Room) {
        val player1 = players[room.info1.uid]
        val player2 = players[room.info2.uid]
        val standardAnswers = room.answers
        val answers1 = room.answers1
        val answers2 = room.answers2
        // 计算时长
        val duration1 = playDuration(room.startTime, checkNotNull(room.submitTime1))
        val duration2 = playDuration(room.startTime, checkNotNull(room.submitTime2))
        // 计算正确数
        var count1 = 0
        var count2 = 0
        for (index in standardAnswers.indices) {
            val answer = standardAnswers[index]
            if (answers1[index] == answer) ++count1
            if (answers2[index] == answer) ++count2
        }
        // 生成结果
        val result1 = LyricsSockets.GameResult(room.info1, count1, duration1)
        val result2 = LyricsSockets.GameResult(room.info2, count2, duration2)
        // 仍然在线的玩家发送结果
        if (player1 != null && player1.room === room) {
            player1.room = null
            player1.manager.send(LyricsSockets.SM.SendResult(result1, result2))
        }
        if (player2 != null && player2.room === room) {
            player2.room = null
            player2.manager.send(LyricsSockets.SM.SendResult(result2, result1))
        }
        // 超过 60% 正确率的胜者存入数据库
        val isWinner1 = count1 > count2 || count1 == count2 && duration1 <= duration2
        (val player, val count, val duration) = if (isWinner1) result1 else result2
        if (count < (LyricsSockets.QUESTION_COUNT * 0.6f).toInt()) return
        val winnerAnswers = (if (isWinner1) answers1 else answers2).toList()
        scope.launch(CoroutineExceptionHandler { _, error -> logger.error("保存猜歌词游戏结果失败", error) }) {
            Coroutines.io {
                mysql.throwInsertSQLGeneratedKey("INSERT INTO game_alone_record (type, uid, question, answer, result) ${values(5)}",
                    Game.GuessLyrics.ordinal, player.uid, room.questions.toJsonString(), winnerAnswers.toJsonString(),
                    LyricsSockets.StorageResult(count, duration).toJsonString())
            }
        }
    }

    private fun playDuration(startTime: Long?, submitTime: Long): Long =
        if (startTime == null || submitTime < startTime) LyricsSockets.PLAYING_TIME
        else (submitTime - startTime).coerceAtMost(LyricsSockets.PLAYING_TIME)

    override suspend fun onMessage(msg: String) {
        val data = msg.parseJsonValue<LyricsSockets.CM>()
        if (data is LyricsSockets.CM.Login) {
            val uid = Coroutines.io { AN.throwExpireToken(data.token) }
            require(uid == data.info.uid)
            val name = Coroutines.io {
                mysql.throwQuerySQLSingle("SELECT name FROM user WHERE uid = ?", uid)["name"].String
            }
            stateMutex.with {
                require(currentPlayer == null && uid !in players)
                val player = Player(uid, name, this)
                currentPlayer = player
                players[uid] = player
                send(LyricsSockets.SM.PlayerList(availablePlayers))
            }
            return
        }

        stateMutex.with { handleMessage(data) }
    }

    private fun handleMessage(data: LyricsSockets.CM) {
        when (data) {
            LyricsSockets.CM.GetPlayers if currentPlayer != null -> send(LyricsSockets.SM.PlayerList(availablePlayers))
            is LyricsSockets.CM.InvitePlayer -> {
                currentPlayer?.then { player ->
                    val target = players[data.targetUid]
                    when {
                        target == null -> send(LyricsSockets.SM.Error("对方未上线"))
                        player.uid == target.uid -> send(LyricsSockets.SM.Error("不能邀请自己"))
                        player.room != null -> send(LyricsSockets.SM.Error("你已在游戏中"))
                        player.invitation != null -> send(LyricsSockets.SM.Error("你已邀请其他人"))
                        target.room != null -> send(LyricsSockets.SM.Error("对方已在游戏中"))
                        else -> {
                            player.invitation = Invitation(target, scope.launch { onInviteTimer(player) })
                            target.manager.send(LyricsSockets.SM.InviteReceived(player.info))
                        }
                    }
                }
            }
            is LyricsSockets.CM.InviteResponse -> {
                currentPlayer?.then { player ->
                    val inviter = players[data.inviterUid]
                    when {
                        inviter == null -> send(LyricsSockets.SM.Error("对方未上线"))
                        player.uid == inviter.uid -> send(LyricsSockets.SM.Error("不能邀请自己"))
                        player.room != null -> send(LyricsSockets.SM.Error("你已在游戏中"))
                        inviter.room != null -> send(LyricsSockets.SM.Error("对方已在游戏中"))
                        else -> {
                            val info = player.info
                            val inviterInfo = inviter.info
                            val invitation = inviter.invitation
                            if (invitation != null && invitation.target === player) {
                                invitation.timer.cancel()
                                inviter.invitation = null
                                if (data.accept) {
                                    player.invitation?.timer?.cancel()
                                    player.invitation = null
                                    val room = Room(inviterInfo, info)
                                    inviter.room = room
                                    player.room = room
                                    scope.launch { prepareGame(room) }
                                    inviter.manager.send(LyricsSockets.SM.GamePrepare(inviterInfo, info))
                                    send(LyricsSockets.SM.GamePrepare(info, inviterInfo))
                                }
                                else inviter.manager.send(LyricsSockets.SM.RefuseInvitation(info))
                            }
                        }
                    }
                }
            }
            is LyricsSockets.CM.SaveAnswer -> {
                currentPlayer?.then { player ->
                    player.room?.then roomState@{ room ->
                        if (room.startTime == null || data.index !in 0 ..< LyricsSockets.QUESTION_COUNT) return@roomState
                        val triple = when (player.uid) {
                            room.info1.uid if room.submitTime1 == null -> Triple(room.answers1, room.info2.uid, room.answers2)
                            room.info2.uid if room.submitTime2 == null -> Triple(room.answers2, room.info1.uid, room.answers1)
                            else -> null
                        }
                        triple?.then { [answers, otherUid, otherAnswers] ->
                            answers[data.index] = data.answer
                            // 通知进度
                            val count = answers.count { it != null }
                            val otherCount = otherAnswers.count { it != null }
                            send(LyricsSockets.SM.AnswerUpdated(count, otherCount))
                            val otherPlayer = players[otherUid]
                            if (otherPlayer != null && otherPlayer.room === room) {
                                otherPlayer.manager.send(LyricsSockets.SM.AnswerUpdated(otherCount, count))
                            }
                        }
                    }
                }
            }
            LyricsSockets.CM.Submit -> {
                currentPlayer?.then { player ->
                    val room = player.room
                    if (room?.startTime != null) submitAnswers(room, player.uid)
                }
            }
            else -> {}
        }
    }

    override suspend fun onError(err: Throwable) {
        send(LyricsSockets.SM.Error("连接服务器异常"))
    }

    override suspend fun onClose() {
        Coroutines.wait {
            stateMutex.with {
                val player = currentPlayer ?: return@with
                currentPlayer = null
                players.remove(player.uid)
                player.invitation?.timer?.cancel()
                player.invitation = null
                player.room?.then { room -> submitAnswers(room, player.uid) }
            }
        }
    }
}
