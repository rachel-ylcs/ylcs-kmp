package love.yinlin.foundation.os.process

actual object SingleInstance {
    // UIAbility 的启动实例由系统根据应用清单管理。
    actual fun run(key: String): Boolean = true
}
