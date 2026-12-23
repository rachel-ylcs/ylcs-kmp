package love.yinlin.foundation.text.semver

enum class VersionOperator(val symbol: String) {
    Less("<"),
    LessOrEqual("<="),
    Greater(">"),
    GreaterOrEqual(">="),
    Equal("="),
}
