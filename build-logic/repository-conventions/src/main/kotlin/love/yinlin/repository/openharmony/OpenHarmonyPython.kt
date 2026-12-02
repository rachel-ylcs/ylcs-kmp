package love.yinlin.repository.openharmony

import org.gradle.api.GradleException
import org.gradle.api.initialization.Settings
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal fun Settings.requireOpenHarmonyPython(configured: String?): Pair<File, String> {
    val override = providers.gradleProperty("harmony.python").orNull ?: configured
    val names = if (harmonyWindows) listOf("python.exe", "python3.exe", "py.exe") else listOf("python3", "python")
    val directories = System.getenv("PATH").orEmpty().split(File.pathSeparator)
        .map { it.trim().trim('"') }.filter(String::isNotEmpty).map(::File)
    val candidates = if (override.isNullOrBlank()) {
        names.flatMap { name -> directories.map { it.resolve(name) } }
    }
    else listOf(File(override).let { if (it.isAbsolute) it else settingsDir.resolve(override) }) +
        directories.map { it.resolve(override) }

    for (candidate in candidates.distinct()) {
        // Windows Store aliases can prompt for installation instead of executing an interpreter.
        if (!candidate.isFile || (harmonyWindows && candidate.parentFile.name.equals("WindowsApps", ignoreCase = true))) continue
        val launcher = if (candidate.name.equals("py.exe", ignoreCase = true)) listOf("-3") else emptyList()
        val command = listOf(candidate.absolutePath) + launcher +
            listOf("-c", "import sys; print(sys.version.split()[0]); print(sys.executable)")
        val process = try { ProcessBuilder(command).redirectErrorStream(true).start() } catch (_: IOException) { continue }
        if (!process.waitFor(3, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            continue
        }
        if (process.exitValue() != 0) continue
        val result = process.inputStream.bufferedReader().use { it.readLines() }
        val version = result.getOrNull(0)?.takeIf { it.startsWith("3.") } ?: continue
        val executable = result.getOrNull(1)?.let(::File)?.takeIf { it.isAbsolute && it.isFile } ?: continue
        return executable.canonicalFile to version
    }

    throw GradleException("[ERROR] OpenHarmony Python — 未找到可运行的 Python 3；请将本机 Python 加入 PATH，或通过 harmony.python 指定可执行文件。")
}
