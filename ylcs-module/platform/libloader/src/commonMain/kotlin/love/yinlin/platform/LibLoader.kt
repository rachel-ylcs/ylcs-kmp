package love.yinlin.platform

expect object LibLoader {
    fun env(name: String)
    fun resource(name: String)
}
