package love.yinlin.gradle

import love.yinlin.gradle.task.BuildDesktopNativeTask
import love.yinlin.gradle.task.CopyDesktopNativeTask
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.attributes.Usage
import org.gradle.api.file.Directory
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.plugin.KotlinBasePlugin
import org.jetbrains.kotlin.gradle.targets.native.internal.KotlinNativeDownloadTask
import java.io.File

private const val NativeUsage = "rachel-desktop-native"
private const val NativeResourcesProperty = "compose.application.resources.dir"

internal fun Project.registerDesktopNative(
    platformSource: Directory,
    jarTaskName: String,
    additionalSources: List<String> = emptyList(),
    inheritedSource: File? = null
) {
    if (isDokkaBuild) return
    val source = if (inheritedSource != null && inheritedSource.resolve("CMakeLists.txt").isFile &&
        !platformSource.file("CMakeLists.txt").asFile.isFile && !platformSource.file("native.ignore").asFile.exists()) {
        layout.projectDirectory.dir(inheritedSource.relativeTo(projectDir).invariantSeparatorsPath)
    }
    else platformSource
    val hasNativeSources = source.file("CMakeLists.txt").asFile.isFile && !source.file("native.ignore").asFile.exists()
    val toolchain = if (hasNativeSources && buildDefaults.platform == BuildPlatform.Windows) windowsDesktopNativeHome() else null
    val producer = tasks.register<BuildDesktopNativeTask>("buildDesktopNative") {
        inputDir.set(source)
        additionalSourceDirs.from((listOfNotNull(inheritedSource) + additionalSources.map(::file)).distinct().filter { it != source.asFile })
        if (toolchain != null) {
            val (home, prepare) = toolchain
            nativeHome.set(home)
            if (prepare != null) dependsOn(prepare)
        }
        onlyIf("CMake sources are present and are not ignored") { ensureNativeBuild(inputDir.get().asFile) }
    }
    tasks.matching { it.name == jarTaskName }.configureEach { dependsOn(producer) }

    val elements = configurations.create("rachelDesktopNativeElements") {
        isCanBeConsumed = true
        isCanBeResolved = false
        attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named<Usage>(NativeUsage))
    }

    artifacts.add(elements.name, producer.flatMap { it.outputFile })
    tasks.withType<CopyDesktopNativeTask>().configureEach {
        nativeLibraries.from(this@registerDesktopNative.desktopNativeLibraries())
    }
    if (jarTaskName == "desktopJar") {
        configureDesktopNativeTest("desktopTest", "desktopTestRuntimeClasspath")
        configureDesktopNativeTest("desktopHarmonyHostTest", "desktopHarmonyHostTestRuntimeClasspath")
    }
    else configureDesktopNativeTest("test", "testRuntimeClasspath")
}

private fun Project.configureDesktopNativeTest(taskName: String, configurationName: String) {
    val runtime = configurations.findByName(configurationName) ?: return
    val resources = stageDesktopNativeRuntime(taskName, runtime)
    tasks.withType<Test>().configureEach {
        if (name == taskName) {
            inputs.files(resources).withPropertyName("desktopNativeResources").withPathSensitivity(PathSensitivity.RELATIVE)
            if (NativeResourcesProperty !in systemProperties) systemProperty(NativeResourcesProperty, resources.get().asFile.absolutePath)
        }
    }
}

/** Registers the same native resources layout for additional desktop JVM processes. */
fun Project.useDesktopNativeRuntimeForJvmExec(select: (String) -> Boolean) {
    if (isDokkaBuild) return
    val runtime = configurations.getByName("desktopRuntimeClasspath")
    val resources = stageDesktopNativeRuntime("desktopJvmExec", runtime)
    tasks.withType<JavaExec>().configureEach {
        if (select(name)) {
            inputs.files(resources).withPropertyName("desktopNativeResources").withPathSensitivity(PathSensitivity.RELATIVE)
            if (NativeResourcesProperty !in systemProperties) systemProperty(NativeResourcesProperty, resources.get().asFile.absolutePath)
        }
    }
}

internal fun Project.stageDesktopNativeRuntime(process: String, runtime: Configuration? = null): Provider<Directory> {
    val destination = layout.buildDirectory.dir("desktopNativeRuntime/$process")
    val libraries = providers.provider { if (runtime == null) desktopNativeLibraries() else desktopNativeLibraries(runtime) }
    val stage = tasks.register<Sync>("stage${process.replaceFirstChar { it.uppercaseChar() }}NativeLibraries") {
        from(libraries)
        into(destination)
    }
    return layout.dir(stage.map { it.destinationDir })
}

private fun Project.windowsDesktopNativeHome(): Pair<Provider<Directory>, TaskProvider<*>?> {
    val taskName = "downloadKotlinNativeDistribution"
    if (taskName in tasks.names) {
        val download = tasks.named<KotlinNativeDownloadTask>(taskName)
        return download.flatMap { it.konanHome } to download
    }

    providers.gradleProperty("kotlin.native.home").orNull?.let { path ->
        val home = layout.projectDirectory.dir(path)
        return providers.provider { home } to null
    }

    // JVM-only projects have no Kotlin/Native target to register KGP's download task.
    val kotlin = (plugins.findPlugin("org.jetbrains.kotlin.multiplatform") ?: plugins.getPlugin("org.jetbrains.kotlin.jvm")) as KotlinBasePlugin
    val kotlinVersion = kotlin.pluginVersion
    val bundle = configurations.detachedConfiguration(dependencies.create("org.jetbrains.kotlin:kotlin-native-prebuilt:$kotlinVersion:windows-x86_64@zip"))
    bundle.isTransitive = false
    val archive = zipTree(bundle.elements.map { it.single().asFile })
    val prepare = tasks.register<Sync>("prepareDesktopKotlinNativeDistribution") {
        group = "native setup"
        description = "Prepare the Kotlin/Native toolchain for Windows JVM JNI sources"
        from(archive)
        into(layout.buildDirectory.dir("desktopNativeToolchain/$kotlinVersion"))
    }
    val home = layout.dir(prepare.map { it.destinationDir.resolve("kotlin-native-prebuilt-windows-x86_64-$kotlinVersion") })
    return home to prepare
}

fun Project.desktopNativeLibraries(): FileCollection {
    val runtime = configurations.findByName("desktopRuntimeClasspath") ?: configurations.getByName("runtimeClasspath")
    return desktopNativeLibraries(runtime)
}

@Suppress("UnstableApiUsage")
private fun Project.desktopNativeLibraries(runtime: Configuration): FileCollection {
    val dependencies = runtime.incoming.artifactView {
        isLenient = true
        componentFilter { it is ProjectComponentIdentifier }
        withVariantReselection()
        attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named<Usage>(NativeUsage))
    }.files
    val ownArtifacts = configurations.getByName("rachelDesktopNativeElements").artifacts.files
    return files(dependencies, ownArtifacts).filter { it.isFile }
}
