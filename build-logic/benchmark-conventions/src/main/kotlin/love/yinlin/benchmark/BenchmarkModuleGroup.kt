package love.yinlin.benchmark

internal class BenchmarkModuleGroup(
    val dependencies: List<Any>,
    private val jvm: Boolean,
    private val web: Boolean,
    private val native: Boolean,
) {
    fun enabledOn(platform: BenchmarkPlatform): Boolean = when (platform) {
        BenchmarkPlatform.Jvm -> jvm
        BenchmarkPlatform.Web -> web
        BenchmarkPlatform.Native -> native
    }
}
