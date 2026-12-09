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

    val cache = rootProject.layout.projectDirectory.dir(".gradle/rachel/ide-klibs").asFile
    val imported = ConcurrentHashMap<File, File>()
    IdeMultiplatformImport.instance(this).registerDependencyTransformer(
        { _, dependencies ->
            dependencies.mapTo(linkedSetOf()) { dependency ->
                if (dependency !is IdeaKotlinResolvedBinaryDependency) return@mapTo dependency
                val original = dependency.classpath
                val classpath = IdeaKotlinClasspath(original.map { file ->
                    if (file.extension == "klib" && file.isFile) imported.computeIfAbsent(file) { unpackForIde(it, cache) }
                    else file
                })
                if (classpath == original) dependency else dependency.copy(classpath = classpath)
            }
        },
        IdeMultiplatformImport.SourceSetConstraint.unconstrained,
        IdeMultiplatformImport.DependencyTransformationPhase.PostDependencyTransformationPhase,
    )
}

private fun unpackForIde(file: File, cache: File): File = ZipFile(file).use { archive ->
    val manifest = archive.getEntry("default/manifest") ?: return file
    val properties = Properties().apply { archive.getInputStream(manifest).use(::load) }
    if (!properties.getProperty("builtins_platform").equals("NATIVE", ignoreCase = true) ||
        properties.getProperty("includedForwardDeclarations").isNullOrBlank()) return file

    // On Windows IDEA may try to write its generated declarations under the KLIB path.
    val digest = MessageDigest.getInstance("SHA-256")
    DigestInputStream(file.inputStream().buffered(), digest).use { it.transferTo(OutputStream.nullOutputStream()) }
    val directory = cache.resolve(HexFormat.of().formatHex(digest.digest()).take(24)).resolve(file.name)
    val destination = directory.toPath()
    if (directory.resolve("default/manifest").isFile) return directory

    Files.createDirectories(destination.parent)
    val staging = Files.createTempDirectory(destination.parent, "unpack-")
    try {
        for (entry in archive.entries().asSequence()) {
            val output = staging.resolve(entry.name).normalize()
            check(output.startsWith(staging)) { "Invalid KLIB entry ${entry.name} in ${file.name}" }
            if (entry.isDirectory) Files.createDirectories(output)
            else {
                Files.createDirectories(output.parent)
                archive.getInputStream(entry).use { Files.copy(it, output) }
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
    directory
}
