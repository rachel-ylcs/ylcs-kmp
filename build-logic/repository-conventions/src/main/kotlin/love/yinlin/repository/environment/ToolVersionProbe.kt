package love.yinlin.repository.environment

import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.IOException
import java.util.concurrent.TimeUnit

internal fun ProviderFactory.probeTool(vararg command: String, timeoutSeconds: Long = 3): String? = of(ToolVersionProbe::class.java) {
    parameters.command.set(command.asList())
    parameters.timeoutSeconds.set(timeoutSeconds)
}.orNull

internal abstract class ToolVersionProbe : ValueSource<String, ToolVersionProbe.Parameters> {
    interface Parameters : ValueSourceParameters {
        val command: ListProperty<String>
        val timeoutSeconds: Property<Long>
    }

    override fun obtain(): String? {
        val process = try {
            ProcessBuilder(parameters.command.get()).redirectErrorStream(true).start()
        }
        catch (_: IOException) {
            return null
        }
        if (!process.waitFor(parameters.timeoutSeconds.get(), TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return null
        }
        if (process.exitValue() != 0) return null
        return process.inputStream.bufferedReader().use { it.readText().trim() }
    }
}
