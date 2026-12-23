package love.yinlin.foundation.text.facade

interface Facade3<T1, T2, T3> : Facade {
    operator fun invoke(value1: T1, value2: T2, value3: T3): String
}
