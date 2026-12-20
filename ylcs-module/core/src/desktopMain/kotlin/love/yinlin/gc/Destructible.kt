package love.yinlin.gc

abstract class Destructible(raii: RAII) {
    val nativeHandle: Long = raii.handle
    init {
        RAII.cleaner.register(this, raii)
    }
}
