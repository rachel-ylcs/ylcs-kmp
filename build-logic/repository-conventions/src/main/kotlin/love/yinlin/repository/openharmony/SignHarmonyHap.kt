package love.yinlin.repository.openharmony

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal fun File.harmonySigningDirectory(): File = resolve("ylcs-app/config/secret")

@DisableCachingByDefault(because = "Signing uses private credentials supplied at execution time")
abstract class SignHarmonyHap : DefaultTask() {
    @get:Input abstract val signingMode: Property<String>
    @get:InputFile abstract val inputHap: RegularFileProperty
    @get:InputFile abstract val sdkManifest: RegularFileProperty
    @get:OutputFile abstract val signedHap: RegularFileProperty
    @get:Internal abstract val localSigningDirectory: DirectoryProperty

    @TaskAction
    fun sign() {
        val environment = System.getenv()
        val mode = signingMode.get()
        fun credential(name: String): String {
            val key = "HARMONY_${mode}_$name"
            return checkNotNull(environment[key]?.takeIf(String::isNotBlank)) { "Set $key for OpenHarmony signing" }
        }
        fun signingFile(name: String, defaultName: String): String {
            val key = "HARMONY_${mode}_$name"
            val file = environment[key]?.takeIf(String::isNotBlank)?.let(::File)
                ?: localSigningDirectory.get().asFile.resolve(defaultName)
            check(file.isAbsolute && file.isFile) { "Set $key to an existing absolute file or add $defaultName to ylcs-app/config/secret" }
            return file.path
        }
        val tool = sdkManifest.get().asFile.parentFile.parentFile.resolve("toolchains/lib/hap-sign-tool.jar")
        check(tool.isFile) { "The selected DevEco SDK lacks hap-sign-tool.jar" }
        val input = inputHap.get().asFile
        val isApp = input.extension.equals("app", ignoreCase = true)
        val staging = temporaryDir.resolve(if (isApp) "signed.app" else "signed.hap")
        Files.deleteIfExists(staging.toPath())
        val java = listOf(harmonyJava(), "-jar", tool.path)
        val variant = mode.lowercase().replaceFirstChar(Char::uppercaseChar)
        val sign = buildList {
            addAll(listOf(
                "sign-app", "-mode", "localSign", "-signAlg", "SHA256withECDSA",
                "-keystoreFile", signingFile("KEYSTORE", "harmonyKey.p12"),
                "-appCertFile", signingFile("CERTIFICATE", "harmony$variant.cer"),
                "-profileFile", signingFile("PROFILE", "harmony$variant.p7b"),
                "-keyAlias", credential("KEY_ALIAS"),
                "-keystorePwd", credential("STORE_PASSWORD"),
                "-keyPwd", credential("KEY_PASSWORD"),
            ))
            if (!isApp) addAll(listOf("-signCode", "1"))
            addAll(listOf("-inFile", input.path, "-outFile", staging.path))
        }
        // Gradle Exec logs command arguments at --info, so keep signer credentials out of that channel.
        check(signer(java + sign) == 0 && staging.isFile) { "Package signing failed. Check the key, certificate and provisioning profile." }
        check(signer(java + listOf("verify-app", "-inFile", staging.path, "-outCertChain", "verified.cer",
            "-outProfile", "verified.p7b")) == 0) { "The signed package failed verification" }
        val output = signedHap.get().asFile
        output.parentFile.mkdirs()
        Files.move(staging.toPath(), output.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun signer(command: List<String>): Int = ProcessBuilder(command)
        .directory(temporaryDir)
        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .start().waitFor()
}
