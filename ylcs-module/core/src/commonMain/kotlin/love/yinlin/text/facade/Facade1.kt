package love.yinlin.text.facade

interface Facade1<T> : Facade {
    operator fun invoke(value: T): String
}
