package love.yinlin.cs

abstract class ServerService(protected val scope: APIScope) {
    abstract val name: String
    abstract val isActive: Boolean
    open suspend fun onStart() { }
    open suspend fun onClose() { }
}
