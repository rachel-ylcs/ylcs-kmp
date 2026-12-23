package love.yinlin.foundation.text.facade

interface Facade2<T1, T2> : Facade {
    operator fun invoke(value1: T1, value2: T2): String
}
