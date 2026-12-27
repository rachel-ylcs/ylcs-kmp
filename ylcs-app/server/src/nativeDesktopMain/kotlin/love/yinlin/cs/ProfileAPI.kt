package love.yinlin.cs

import io.github.smyrgeorge.sqlx4k.SQLError
import love.yinlin.cs.service.throwExecuteSQL
import love.yinlin.cs.service.throwQuerySQL
import love.yinlin.cs.service.throwQuerySQLSingle
import love.yinlin.data.rachel.account.SigninData
import love.yinlin.data.rachel.follows.FollowStatus
import love.yinlin.data.rachel.profile.UserConstraint
import love.yinlin.data.rachel.profile.UserNotification
import love.yinlin.data.rachel.profile.UserProfile
import love.yinlin.exception.catchingError
import love.yinlin.lang.then
import love.yinlin.serialization.Int
import love.yinlin.serialization.IntNull
import love.yinlin.serialization.Object
import love.yinlin.serialization.jsonObject
import love.yinlin.serialization.to
import love.yinlin.serialization.toJson
import love.yinlin.time.Clock
import love.yinlin.time.CurrentString

fun ServerScope.profileAPI() {
    ApiProfileGetProfile.response { token ->
        val uid = AN.throwExpireToken(token)
        val profile = mysqlService.throwTransaction { transaction ->
            val user = transaction.throwQuerySQLSingle("""
                SELECT u1.uid, u1.name, u1.privilege, u1.signature, u1.label, u1.exp, u1.coin, u1.follows, u1.followers, u2.name AS inviterName, d.signin
                FROM user AS u1
                JOIN user_data AS d ON d.uid = u1.uid
                LEFT JOIN user AS u2 ON u2.uid = u1.inviter
                WHERE u1.uid = ?
            """, uid)
            val mail = transaction.throwQuerySQLSingle(" SELECT COUNT(*) AS mailCount FROM mail WHERE processed = 0 AND uid = ?", uid)
            val profile = user.to<UserProfile>().copy(notification = UserNotification(
                mailCount = mail["mailCount"].Int,
                signinData = user["signin"]!!.to(SigninData.Serializer)
            ))
            transaction.throwExecuteSQL("UPDATE user SET lastTime = ? WHERE uid = ?", Clock.CurrentString, uid)
            profile
        }
        result(profile)
    }

    ApiProfileGetPublicProfile.response { token, uid2 ->
        checker {
            ID check uid2
        }

        val uid1 = token?.let { AN.throwExpireToken(it) }
        val user = mysqlService.throwQuerySQLSingle("""
            SELECT u.uid, u.name, u.signature, u.label, u.exp, u.follows, u.followers,
                CAST(f1.isBlocked AS SIGNED) AS relationship1, CAST(f2.isBlocked AS SIGNED) AS relationship2
            FROM user AS u
            LEFT JOIN follows AS f1 ON f1.uid1 = ? AND f1.uid2 = u.uid
            LEFT JOIN follows AS f2 ON f2.uid1 = u.uid AND f2.uid2 = ?
            WHERE u.uid = ?
        """, uid1, uid1, uid2)
        val status: FollowStatus = if (uid1 == null) FollowStatus.UNAUTHORIZE
        else if (uid1 == uid2) FollowStatus.SELF
        else {
            val relationship1 = user["relationship1"].IntNull?.let { it != 0 }
            val relationship2 = user["relationship2"].IntNull?.let { it != 0 }
            if (relationship2 != true) when (relationship1) {
                null -> FollowStatus.UNFOLLOW
                true -> FollowStatus.BLOCKED
                false -> FollowStatus.FOLLOW
            }
            else if (relationship1 == true) FollowStatus.BIDIRECTIONAL_BLOCK
            else FollowStatus.BLOCK
        }
        result(jsonObject {
            merge(user)
            "status" with status.toJson()
        }.to())
    }

    ApiProfileUpdateName.response { token, name ->
        checker {
            Username check name
        }

        val uid = AN.throwExpireToken(token)
        val cost = UserConstraint.RENAME_COIN_COST
        val nameTaken = "ID\"${name}\"已被注册"
        mysqlService.throwTransaction { transaction ->
            val user = transaction.throwQuerySQL("SELECT coin FROM user WHERE uid = ? FOR UPDATE", uid).firstOrNull()?.Object
            if (transaction.throwQuerySQL("SELECT 1 FROM user WHERE name = ?", name).isNotEmpty()) failure(nameTaken)
            if (user == null || user["coin"].Int < cost) failure("你的银币不够哦")
            catchingError {
                transaction.throwExecuteSQL(
                    """
                    UPDATE user SET name = ?, coin = coin - ? WHERE uid = ? AND coin >= ?
                """, name, cost, uid, cost
                )
            }?.then { error ->
                if (error is SQLError && error.nativeCode == 1062) failure(nameTaken)
                throw error
            }
        }
    }

    ApiProfileUpdateSignature.response { token, signature ->
        checker {
            NotEmpty check signature
        }

        val uid = AN.throwExpireToken(token)
        mysqlService.throwExecuteSQL("UPDATE user SET signature = ? WHERE uid = ?", signature, uid)
    }

    ApiProfileUpdateAvatar.response { token, avatar ->
        val uid = AN.throwExpireToken(token)
        avatar.copy(ServerRes.Users.User(uid).avatar)
    }

    ApiProfileUpdateWall.response { token, wall ->
        val uid = AN.throwExpireToken(token)
        wall.copy(ServerRes.Users.User(uid).wall)
    }

    ApiProfileResetPicture.response { token ->
        val uid = AN.throwExpireToken(token)
        val userPath = ServerRes.Users.User(uid)
        ServerStaticRes.Assets.DefaultAvatar.copy(userPath.avatar)
        ServerStaticRes.Assets.DefaultWall.copy(userPath.wall)
    }

    ApiProfileSignin.response { token ->
        val uid = AN.throwExpireToken(token)
        mysqlService.throwTransaction { transaction ->
            transaction.throwQuerySQLSingle("SELECT uid FROM user WHERE uid = ? FOR UPDATE", uid)
            val userData = transaction.throwQuerySQLSingle("SELECT signin FROM user_data WHERE uid = ? FOR UPDATE", uid)
            // 查询是否签到 ... 签到记录46字节(368位)
            val signinData = userData["signin"]!!.to(SigninData.Serializer)
            signinData.check { isSignin, byteValue, byteIndex, bitIndex ->
                if (!isSignin) {
                    // 更新签到值，银币增加
                    signinData[byteIndex] = (byteValue or (1 shl bitIndex)).toByte()
                    transaction.throwExecuteSQL("UPDATE user SET exp = exp + 1, coin = coin + 1 WHERE uid = ?", uid)
                    transaction.throwExecuteSQL("UPDATE user_data SET signin = ? WHERE uid = ?", signinData.data, uid)
                }
                result(isSignin, signinData)
            }
        }
    }
}
