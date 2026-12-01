package love.yinlin.repository.openharmony

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import javax.inject.Inject

@DisableCachingByDefault(because = "This task verifies the installed host executables")
abstract class VerifyHarmonySdk @Inject constructor(private val process: ExecOperations) : DefaultTask() {
    @get:InputFile abstract val source: RegularFileProperty
    @get:Optional @get:InputFile abstract val kotlinClang: RegularFileProperty
    @get:Internal abstract val nativeSdk: DirectoryProperty
    @get:Internal abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun verify() {
        val sdk = nativeSdk.get().asFile
        val output = outputDirectory.get().asFile.apply { mkdirs() }
        val clang = sdk.resolve("llvm/bin/clang$harmonyExe").absolutePath
        val readobj = sdk.resolve("llvm/bin/llvm-readobj$harmonyExe").absolutePath
        val target = listOf("--target=aarch64-linux-ohos", "--sysroot=${sdk.resolve("sysroot")}", "-fPIC")
        val linker = mutableListOf<String>()
        var input = source.get().asFile.absolutePath
        var outputName = "librachel_ohos_sdk_probe.so"
        kotlinClang.orNull?.asFile?.let { compiler ->
            val lld = compiler.resolveSibling("ld.lld$harmonyExe")
            check(lld.isFile) { "Missing Kotlin/Native linker at $lld" }
            val llvm = listOf(compiler.absolutePath) + target
            process.harmonyCommand(llvm + listOf("-O2", "-emit-llvm", "-c", input, "-o", "sdk-probe-kotlin.bc"), output)
            process.harmonyCommand(llvm + listOf("-x", "ir", "-c", "sdk-probe-kotlin.bc", "-o", "sdk-probe-kotlin.o"), output)
            linker.add("--ld-path=$lld")
            input = "sdk-probe-kotlin.o"
            outputName = "librachel_ohos_kotlin_llvm_probe.so"
        }
        process.harmonyCommand(listOf(clang) + target + linker + listOf("-shared", "-Wl,--no-undefined", input, "-o", outputName), output)
        val elf = process.harmonyCommand(listOf(readobj, "--file-header", "--needed-libs", outputName), output, capture = true)
        check("EM_AARCH64" in elf && "SharedObject" in elf) { "Expected an AArch64 ELF shared object at ${output.resolve(outputName)}" }
        logger.lifecycle("OpenHarmony ARM64 SDK probe passed: ${output.resolve(outputName)}")
    }
}
