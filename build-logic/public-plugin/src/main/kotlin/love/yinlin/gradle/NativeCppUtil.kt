package love.yinlin.gradle

import love.yinlin.gradle.task.BuildNativeCppTask
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.tasks.PathSensitivity
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.ExternalKotlinTargetApi
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.plugin.ide.IdeMultiplatformImport
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.native.internal.KotlinNativeDownloadTask
import org.jetbrains.kotlin.konan.target.HostManager
import java.io.File

@OptIn(ExternalKotlinTargetApi::class)
internal fun Project.getCppMain(sourceSets: NamedDomainObjectContainer<KotlinSourceSet>): KotlinSourceSet {
    val sourceSet = sourceSets.maybeCreate("cppMain").apply {
        dependsOn(sourceSets.getByName("commonMain"))
        kotlin.setSrcDirs(emptyList<String>())
        kotlin.exclude("**")
        resources.setSrcDirs(emptyList<String>())
    }
    val directory = file("src/cppMain")
    val harmonyMirror = gradle.parent != null && gradle.extensions.extraProperties.has("rachel.harmony.projects")
    if (directory.isDirectory && !harmonyMirror) {
        IdeMultiplatformImport.instance(this).registerImportAction {
            // The IDE reads the source roots. The exclusion above keeps their contents out of compilation.
            sourceSet.kotlin.srcDir(directory)
        }
    }
    return sourceSet
}

internal fun Project.inheritedCppSource(compilation: KotlinCompilation<*>): File? {
    if (compilation.allKotlinSourceSets.none { it.name == "cppMain" }) return null
    return file("src/cppMain/cpp").takeIf { it.isDirectory && !it.resolve("native.ignore").exists() }
}

internal fun Project.registerNativeCpp(extension: KotlinMultiplatformExtension, sharedSources: () -> List<Directory>) {
    val desktopSources = file("src/nativeDesktopMain/cpp")
    val legacySource = if (desktopSources.resolve("CMakeLists.txt").isFile) desktopSources else file("src/nativeMain/cpp")
    val sourceDirectories by lazy { sharedSources().map { it.asFile } }
    extension.targets.withType<KotlinNativeTarget>().configureEach {
        if (konanTarget.name !in setOf("mingw_x64", "linux_x64", "macos_arm64")) return@configureEach
        val compilation = compilations.getByName("main")
        val targetSource = file("src/${compilation.defaultSourceSet.name}/cpp")
        val platformSource = targetSource.takeIf { it.resolve("CMakeLists.txt").isFile || it.resolve("native.ignore").exists() } ?: legacySource.takeIf {
            compilation.allKotlinSourceSets.any { it.name == "nativeDesktopMain" || it.name == "nativeMain" }
        }
        registerSourceSetCpp(this, platformSource, { sourceDirectories })
    }
}

internal fun Project.registerIosCpp(target: KotlinNativeTarget, sources: Set<String>) {
    registerSourceSetCpp(target, file("src/iosMain/cpp"), { sources.map(::file) }) {
        cmakeOptions.add("CMAKE_OSX_DEPLOYMENT_TARGET" to buildDefaults.ios.target)
    }
}

internal fun Project.registerHarmonyCpp(target: KotlinNativeTarget, sources: Set<String>) {
    registerSourceSetCpp(target, file("src/harmonyMain/cpp"), { sources.map(::file) })
}

private fun Project.registerSourceSetCpp(
    target: KotlinNativeTarget,
    platformSource: File?,
    sharedSources: () -> List<File>,
    configure: BuildNativeCppTask.() -> Unit = {}
) {
    val inherited = inheritedCppSource(target.compilations.getByName("main"))
    val source = platformSource?.takeIf { it.resolve("CMakeLists.txt").isFile || it.resolve("native.ignore").exists() } ?: inherited ?: return
    if (!source.resolve("CMakeLists.txt").isFile || source.resolve("native.ignore").exists()) return
    registerCmakeCpp(target, source, (listOfNotNull(inherited) + sharedSources()).distinct().filter { it != source }, configure)
}

private fun Project.registerCmakeCpp(target: KotlinNativeTarget, source: File, sharedSources: List<File> = emptyList(), configure: BuildNativeCppTask.() -> Unit = {}) {
    val compilation = target.compilations.getByName("main")
    compilation.cinterops.configureEach {
        includeDirs(source, *sharedSources.toTypedArray())
    }
    if (isDokkaBuild) return

    // Keep the input paths independent of task outputs so CI can restore the archives on another host.
    val nativeLibraries = layout.buildDirectory.dir("nativeCpp/${target.name}/lib")
    val producer = tasks.register<BuildNativeCppTask>("build${target.name.replaceFirstChar(Char::uppercase)}Native") {
        description = "Build C/C++ sources for the ${target.name} Kotlin/Native target"
        nativeTarget.set(target.konanTarget.name)
        inputDir.set(source)
        inputDir.disallowChanges()
        if (sharedSources.isNotEmpty()) {
            extraSourceFiles.from(sharedSources.map { fileTree(it) { exclude("**/.git", "**/.git/**", "**/build/**") } })
            cmakeOptions.add("RACHEL_CPP_SOURCE_DIRS" to sharedSources.joinToString(";") { it.invariantSeparatorsPath })
        }
        val distribution = tasks.named<KotlinNativeDownloadTask>("downloadKotlinNativeDistribution")
        nativeHome.set(distribution.flatMap { it.konanHome })
        dependsOn(distribution)
        libraryDirectory.set(nativeLibraries)
        cmakeBuildDirectory.set(layout.buildDirectory.dir("nativeCppBuild/${target.name}"))
        onlyIf("The Kotlin/Native toolchain supports this target on the current host") { HostManager().isEnabled(target.konanTarget) }
        configure()
    }
    compilation.cinterops.configureEach {
        extraOpts("-libraryPath", nativeLibraries.get().asFile.invariantSeparatorsPath)
        tasks.named(interopProcessingTaskName).configure {
            dependsOn(producer)
            inputs.files(nativeLibraries.map { it.asFileTree.matching { include("**/*.a", "**/*.lib") } })
                .withPropertyName("nativeCppLibraries")
                .withPathSensitivity(PathSensitivity.RELATIVE)
        }
    }
    compilation.compileTaskProvider.configure { dependsOn(producer) }
}
