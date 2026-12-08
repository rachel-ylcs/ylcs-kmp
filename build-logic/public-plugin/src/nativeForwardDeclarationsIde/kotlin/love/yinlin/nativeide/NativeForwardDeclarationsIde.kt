@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.kotlin.gradle.ExternalKotlinTargetApi::class)

package love.yinlin.nativeide

import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinClasspath
import org.jetbrains.kotlin.gradle.idea.tcs.IdeaKotlinResolvedBinaryDependency
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImport
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

internal fun Project.configureNativeForwardDeclarationsIde() {
    if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return
    val property = "rachel.nativeIde.forwardDeclarations"
    if (extensions.extraProperties.has(property)) return
    extensions.extraProperties.set(property, true)

    val cache = rootProject.layout.projectDirectory.dir(".gradle/rachel/ide-klibs-v2").asFile
    val imported = ConcurrentHashMap<File, File>()
    IdeMultiplatformImport.instance(this).registerDependencyTransformer(
        { _, dependencies ->
            dependencies.mapTo(linkedSetOf()) { dependency ->
                if (dependency !is IdeaKotlinResolvedBinaryDependency) return@mapTo dependency
                val original = dependency.classpath
                val classpath = IdeaKotlinClasspath(original.map { file ->
                    imported.computeIfAbsent(file) { prepareKlibForIde(it, cache) }
                })
                if (classpath == original) dependency else dependency.copy(classpath = classpath)
            }
        },
        IdeMultiplatformImport.SourceSetConstraint.unconstrained,
        IdeMultiplatformImport.DependencyTransformationPhase.PostDependencyTransformationPhase,
    )
}

private fun prepareKlibForIde(file: File, cache: File): File {
    if (file.isFile && file.extension == "klib") return unpackForIde(file, cache)
    val manifest = file.resolve("default/manifest")
    if (!manifest.isFile) return file

    val properties = Properties().apply { manifest.inputStream().use(::load) }
    if ("ohos_arm64" !in properties.getProperty("native_targets", "").split(' ')) return file
    val structs = properties.forwardStructs()
    if (structs.isEmpty()) return file

    val digest = MessageDigest.getInstance("SHA-256")
    val files = file.resolve("default").walkTopDown().filter(File::isFile).sortedBy { it.relativeTo(file).invariantSeparatorsPath }
    for (entry in files) {
        digest.update(entry.relativeTo(file).invariantSeparatorsPath.encodeToByteArray())
        digest.update(0.toByte())
        digest.updateFrom(entry)
    }
    return storeIdeKlib(cache, file, digest, structs) { staging ->
        check(file.resolve("default").copyRecursively(staging.resolve("default"))) { "Cannot copy KLIB ${file.name} for IDEA" }
    }
}

private fun unpackForIde(file: File, cache: File): File = ZipFile(file).use { archive ->
    val manifest = archive.getEntry("default/manifest") ?: return file
    val properties = Properties().apply { archive.getInputStream(manifest).use(::load) }
    if (!properties.getProperty("builtins_platform").equals("NATIVE", ignoreCase = true) ||
        properties.getProperty("includedForwardDeclarations").isNullOrBlank()) return file

    val digest = MessageDigest.getInstance("SHA-256")
    digest.updateFrom(file)
    storeIdeKlib(cache, file, digest, properties.forwardStructs()) { staging ->
        val root = staging.toPath()
        for (entry in archive.entries().asSequence()) {
            val output = root.resolve(entry.name).normalize()
            check(output.startsWith(root)) { "Invalid KLIB entry ${entry.name} in ${file.name}" }
            if (entry.isDirectory) Files.createDirectories(output)
            else {
                Files.createDirectories(output.parent)
                archive.getInputStream(entry).use { Files.copy(it, output) }
            }
        }
    }
}

private fun MessageDigest.updateFrom(file: File) {
    DigestInputStream(file.inputStream().buffered(), this).use { it.transferTo(OutputStream.nullOutputStream()) }
}

private fun Properties.forwardStructs(): List<String> = getProperty("includedForwardDeclarations", "").split(' ')
    .filter { it.startsWith("cnames.structs.") }.map { it.removePrefix("cnames.structs.") }.distinct()

private fun storeIdeKlib(cache: File, file: File, digest: MessageDigest, structs: List<String>, populate: (File) -> Unit): File {
    val directory = cache.resolve(HexFormat.of().formatHex(digest.digest()).take(24)).resolve(file.name)
    val destination = directory.toPath()
    if (directory.resolve("default/manifest").isFile) return directory

    Files.createDirectories(destination.parent)
    val staging = Files.createTempDirectory(destination.parent, "unpack-")
    try {
        val stagedLibrary = staging.toFile()
        populate(stagedLibrary)
        if (structs.isNotEmpty()) {
            // IDEA indexes these sources through its forward-declaration library roots. On Windows
            // its generator writes under the KLIB path but refreshes a different directory.
            stagedLibrary.resolve("cnames.structs.kt").bufferedWriter().use { writer ->
                writer.appendLine("package cnames.structs")
                writer.appendLine()
                for (struct in structs) {
                    writer.appendLine("@kotlinx.cinterop.ExperimentalForeignApi class `$struct` private constructor(rawPtr: kotlinx.cinterop.NativePtr) : kotlinx.cinterop.COpaque(rawPtr)")
                }
            }
        }
        try {
            Files.move(staging, destination, StandardCopyOption.ATOMIC_MOVE)
        }
        catch (error: IOException) {
            if (!directory.resolve("default/manifest").isFile) throw error
        }
    }
    finally { staging.toFile().deleteRecursively() }
    return directory
}
