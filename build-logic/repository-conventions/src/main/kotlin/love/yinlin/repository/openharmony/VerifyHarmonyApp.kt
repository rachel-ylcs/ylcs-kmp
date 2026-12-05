package love.yinlin.repository.openharmony

import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import javax.imageio.ImageIO
import javax.inject.Inject

@DisableCachingByDefault(because = "Installs and observes an application on an external emulator")
abstract class VerifyHarmonyApp @Inject constructor(private val process: ExecOperations) : DefaultTask() {
    @get:InputFile abstract val hdc: RegularFileProperty
    @get:Internal abstract val sdkLibraries: DirectoryProperty
    @get:Input abstract val target: Property<String>
    @get:InputFile abstract val inputHap: RegularFileProperty
    @get:Internal abstract val signedHap: RegularFileProperty
    @get:InputFile abstract val appManifest: RegularFileProperty
    @get:Internal abstract val screenshotDirectory: DirectoryProperty

    @TaskAction
    fun verify() {
        check(remote("shell", "uname", "-m") in setOf("aarch64", "arm64")) { "Set -Pharmony.target to an ARM64 emulator" }
        val udidOutput = remote("shell", "bm", "get", "--udid")
        val udid = checkNotNull(Regex("""\b[0-9a-fA-F]{64}\b""").find(udidOutput)) { "The emulator did not return a UDID" }.value
        val manifest = JsonSlurper().parse(appManifest.get().asFile) as Map<*, *>
        val bundle = (manifest["app"] as Map<*, *>)["bundleName"] as String
        val signed = signedHap.get().asFile
        HarmonyEmulatorSigning.sign(process, sdkLibraries.get().asFile, bundle, udid, inputHap.get().asFile, signed)
        val install = remote("install", "-r", signed.absolutePath)
        check("install bundle successfully" in install) { install }
        remote("shell", "aa", "force-stop", bundle)
        val start = remote("shell", "aa", "start", "-a", "EntryAbility", "-b", bundle, "-m", "entry")
        check("start ability successfully" in start) { start }
        val pid = awaitValue("the $bundle process") {
            Regex("""\d+""").matchEntire(remote("shell", "pidof", bundle))?.value
        }
        val first = awaitFrame(pid, 0)
        val (backend, x, y) = first.destructured
        remote("shell", "uitest", "uiInput", "click", x, y)
        val second = awaitFrame(pid, 1)
        val screenshot = captureScreenshot(pid)
        logger.lifecycle("Verified native Compose counter: pid=$pid, backend=$backend → ${second.groupValues[1]}, count=0 → 1")
        logger.lifecycle("OpenHarmony app screenshot: $screenshot")
    }

    private fun awaitFrame(pid: String, count: Int): MatchResult {
        val frame = Regex("""PASS pid=$pid count=$count backend=(Vulkan|OpenGL) button=(\d+),(\d+)""", RegexOption.IGNORE_CASE)
        val timeout = if (count == 0) Duration.ofSeconds(90) else Duration.ofSeconds(45)
        return awaitValue("the rendered count=$count frame for PID $pid", timeout) {
            val logs = remote("shell", "hilog", "-x", "-T", "RachelHarmonyExample")
            val failure = logs.lineSequence().firstOrNull { "FAIL pid=$pid " in it }
            check(failure == null) { failure.orEmpty() }
            frame.findAll(logs).lastOrNull()
        }
    }

    private fun <T : Any> awaitValue(description: String, timeout: Duration = Duration.ofSeconds(45), poll: () -> T?): T {
        val deadline = System.nanoTime() + timeout.toNanos()
        do {
            poll()?.let { return it }
            Thread.sleep(1000)
        } while (System.nanoTime() < deadline)
        error("The emulator did not report $description")
    }

    private fun captureScreenshot(pid: String): File {
        val directory = screenshotDirectory.get().asFile
        Files.createDirectories(directory.toPath())
        val timestamp = Instant.now().toString().replace(':', '-')
        val name = "rachel-harmony-app-$timestamp-pid-$pid.png"
        val deviceFile = "/data/local/tmp/$name"
        val temporary = File.createTempFile(".rachel-harmony-app-", ".png", directory)
        try {
            val result = remote("shell", "snapshot_display", "-f", deviceFile, "-t", "png")
            check("success: snapshot display" in result) { result }
            remote("file", "recv", deviceFile, temporary.absolutePath)
            check(ImageIO.read(temporary) != null) { "The emulator did not return a readable PNG" }
            val screenshot = directory.resolve(name)
            Files.move(temporary.toPath(), screenshot.toPath())
            return screenshot
        }
        finally {
            Files.deleteIfExists(temporary.toPath())
            runCatching { remote("shell", "rm", "-f", deviceFile) }
                .onFailure { logger.warn("Could not remove the temporary emulator screenshot: ${it.message}") }
        }
    }

    private fun remote(vararg args: String): String {
        val result = ByteArrayOutputStream()
        process.exec {
            commandLine(listOf(hdc.get().asFile.absolutePath, "-t", target.get()) + args)
            standardOutput = result
        }
        return result.toString(Charsets.UTF_8).trim()
    }
}
