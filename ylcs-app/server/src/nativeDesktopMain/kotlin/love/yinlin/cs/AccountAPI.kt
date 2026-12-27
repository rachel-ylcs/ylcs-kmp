package love.yinlin.cs

import love.yinlin.cs.service.querySQLSingle
import love.yinlin.cs.service.throwExecuteSQL
import love.yinlin.cs.service.throwInsertSQLGeneratedKey
import love.yinlin.cs.service.throwQuerySQL
import love.yinlin.cs.service.throwQuerySQLSingle
import love.yinlin.cs.service.values
import love.yinlin.cs.user.Token
import love.yinlin.data.rachel.mail.Mail
import love.yinlin.data.rachel.profile.UserPrivilege
import love.yinlin.foundation.digest.MD5
import love.yinlin.serialization.Int
import love.yinlin.serialization.IntNull
import love.yinlin.serialization.Object
import love.yinlin.serialization.String
import love.yinlin.time.Clock
import love.yinlin.time.CurrentString

fun ServerScope.accountAPI() {
    ApiAccountGetInviters.response {
        val inviters = mysqlService.throwQuerySQL("SELECT name FROM user WHERE (privilege & ${UserPrivilege.VIP_ACCOUNT}) != 0")
        result(inviters.map { it.Object["name"].String })
    }

    ApiAccountLogin.response { name, pwd, platform ->
        checker {
            Username check name
            Password check pwd
        }

        val user = mysqlService.querySQLSingle("SELECT uid, pwd FROM user WHERE name = ?", name) ?: failure("ID未注册")
        if (user["pwd"].String != MD5().encodeToHex(pwd)) failure("密码错误")
        val uid = user["uid"].Int
        // 根据 uid, platform, timestamp 生成 token
        result(AN.throwGenerateToken(Token(uid, platform)))
    }

    ApiAccountLogOff.response { token ->
        AN.removeToken(token)
    }

    ApiAccountUpdateToken.response { token ->
        result(AN.throwReGenerateToken(token))
    }

    ApiAccountValidateToken.response { token ->
        result(AN.checkToken(token))
    }

    ApiAccountRegister.response { name, pwd, inviterName ->
        checker {
            Username check [name, inviterName]
            Password check pwd
        }

        // 查询ID是否注册过或是否正在审批
        if (mysqlService.querySQLSingle("""
            SELECT name FROM user WHERE name = ?
            UNION
            SELECT param1 FROM mail WHERE param1 = ? AND filter = '${Mail.Filter.Register}'
        """, name, name) != null) failure("\"${name}\"已注册或正在注册审批中")

        // 检查邀请人是否有审核资格
        val inviter = mysqlService.querySQLSingle("""
                SELECT uid, privilege FROM user WHERE (privilege & ${UserPrivilege.VIP_ACCOUNT}) != 0 AND name = ?
            """, inviterName)
        if (inviter == null) failure("邀请人\"${inviterName}\"不存在")
        if (!UserPrivilege.vipAccount(inviter["privilege"].Int)) failure("邀请人\"${inviterName}\"无审核资格")

        // 提交申请
        mysqlService.throwExecuteSQL("""
            INSERT INTO mail(uid, type, title, content, filter, param1, param2) ${values(7)}
        """, inviter["uid"].Int, Mail.Type.DECISION, "用户注册审核",
            "小银子\"${name}\"填写你作为邀请人注册，是否同意？",
            Mail.Filter.Register.toString(), name, MD5().encodeToHex(pwd))
    }

    callMap[Mail.Filter.Register] = { transaction, (val inviterID = uid, val registerName = param1, val registerPwd = param2) ->
        val createTime = Clock.CurrentString
        val registerID = transaction.throwInsertSQLGeneratedKey("""
            INSERT INTO user(name, pwd, inviter, createTime, lastTime) ${values(5)}
        """, registerName, registerPwd, inviterID, createTime, createTime).toInt()
        transaction.throwExecuteSQL("INSERT INTO user_data(uid) ${values(1)}", registerID)
        if (registerID == 0) failure("\"${registerName}\"已注册")
        // 处理用户目录
        val userPath = ServerRes.Users.User(registerID)
        // 如果用户目录存在则先删除
        userPath.delete()
        // 创建用户目录
        userPath.mkdir()
        // 创建用户图片目录
        userPath.Pics().mkdir()
        // 复制初始资源
        ServerStaticRes.Assets.DefaultAvatar.copy(userPath.avatar)
        ServerStaticRes.Assets.DefaultWall.copy(userPath.wall)
        "注册用户\"${registerName}\"成功"
    }

    ApiAccountForgotPassword.response { name, pwd ->
        checker {
            Username check name
            Password check pwd
        }

        // 先确定加锁顺序，事务内再核对账号和邀请关系。
        val applicant = mysqlService.throwQuerySQL("SELECT uid, inviter FROM user WHERE name = ?", name)
            .firstOrNull()?.Object ?: failure("ID\"${name}\"未注册")
        val uid = applicant["uid"].Int
        val inviterUid = applicant["inviter"].IntNull ?: failure("原始ID请联系管理员修改密码")
        val inviterFirst = inviterUid < uid
        val inviterQuery = "SELECT name, privilege FROM user WHERE uid = ? FOR SHARE"
        val passwordHash = MD5().encodeToHex(pwd)
        mysqlService.throwTransaction { transaction ->
            val earlierInviter = if (inviterFirst) transaction.throwQuerySQL(inviterQuery, inviterUid).firstOrNull()?.Object else null
            val user = transaction.throwQuerySQL(
                "SELECT inviter, CAST(name = ? AS SIGNED) AS nameMatches FROM user WHERE uid = ? FOR UPDATE", name, uid
            ).firstOrNull()?.Object ?: failure("账号信息已变更，请重试")
            if (user["nameMatches"].Int == 0) failure("账号信息已变更，请重试")
            val currentInviterUid = user["inviter"].IntNull ?: failure("原始ID请联系管理员修改密码")
            if (currentInviterUid != inviterUid) failure("账号信息已变更，请重试")

            // 检查邀请人是否有审核资格
            val inviter = (if (inviterFirst) earlierInviter else transaction.throwQuerySQL(inviterQuery, inviterUid).firstOrNull()?.Object)
                ?: failure("邀请人不存在")
            val inviterName = inviter["name"].String
            if (!UserPrivilege.vipAccount(inviter["privilege"].Int)) failure("邀请人\"${inviterName}\"无审核资格")

            // 目标用户行锁串行化同一账号的找回申请
            if (transaction.throwQuerySQL("""
                SELECT 1 FROM mail
                WHERE uid = ? AND filter = '${Mail.Filter.ForgotPassword}' AND param1 = ? AND processed = 0
                LIMIT 1
            """, inviterUid, name).isNotEmpty()) failure("已提交过审批，请等待邀请人\"${inviterName}\"审核")

            transaction.throwExecuteSQL("""
                INSERT INTO mail(uid, type, title, content, filter, param1, param2) ${values(7)}
            """, inviterUid, Mail.Type.DECISION, "用户修改密码审核",
                "\"${name}\"需要修改密码，是否同意？", Mail.Filter.ForgotPassword.toString(), name, passwordHash)
        }
    }

    callMap[Mail.Filter.ForgotPassword] = { transaction, (val name = param1, val pwd = param2) ->
        val user = transaction.querySQLSingle("SELECT uid FROM user WHERE name = ? FOR UPDATE", name) ?: failure("用户不存在")
        transaction.throwExecuteSQL("UPDATE user SET pwd = ? WHERE name = ?", pwd, name)
        // 清除修改密码用户的 Token
        AN.removeAllTokens(user["uid"].Int)
        "\"${name}\"修改密码成功"
    }

    ApiAccountChangePassword.response { token, oldPwd, newPwd ->
        checker {
            Password check [oldPwd, newPwd]
        }

        val uid = AN.throwExpireToken(token)
        val oldPwdMd5 = MD5().encodeToHex(oldPwd)
        val newPwdMd5 = MD5().encodeToHex(newPwd)
        mysqlService.throwTransaction { transaction ->
            val user = transaction.throwQuerySQLSingle("SELECT pwd FROM user WHERE uid = ? FOR UPDATE", uid)
            if (user["pwd"].String != oldPwdMd5) failure("原密码错误")
            if (oldPwdMd5 == newPwdMd5) failure("原密码与新密码相同")
            transaction.throwExecuteSQL("UPDATE user SET pwd = ? WHERE uid = ?", newPwdMd5, uid)
        }
        AN.removeAllTokens(uid)
    }
}
