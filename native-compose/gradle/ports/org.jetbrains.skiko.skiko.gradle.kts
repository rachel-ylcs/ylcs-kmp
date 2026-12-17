@file:OptIn(ExperimentalKotlinGradlePluginApi::class)

import groovy.json.JsonSlurper
import love.yinlin.adaptation.loadAdaptation
import love.yinlin.nativebridge.NativeForwardDeclarationsIdePlugin
import org.jetbrains.dokka.gradle.DokkaExtension
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinPublicationFormat
import org.jetbrains.kotlin.konan.target.HostManager
import org.jetbrains.skiko.build.configuration.configureNativeTarget
import org.jetbrains.skiko.build.context.SkikoProjectContext
import org.jetbrains.skiko.build.context.supportNativeWindows
import org.jetbrains.skiko.build.cpp.CompileSkikoCppTask
import org.jetbrains.skiko.build.cpp.StripCoffDirectivesTask
import org.jetbrains.skiko.build.utils.Arch
import org.jetbrains.skiko.build.utils.OS
import java.util.Properties

buildscript {
    repositories { mavenCentral() }
    dependencies { classpath(libs.dokka.gradlePlugin) }
}

plugins {
    kotlin("multiplatform")
    `maven-publish`
    signing
    id("org.gradle.crypto.checksum")
    id("love.yinlin.native-dokka") apply false
    id("love.yinlin.adaptation") apply false
    id("love.yinlin.native-bridge") apply false
    id("love.yinlin.native-vendor-diagnostics") apply false
}

val nativeComposeDirectory = buildFile.canonicalFile.parentFile.parentFile.parentFile
val adaptationDirectory = loadAdaptation(nativeComposeDirectory.parentFile.resolve("ylcs-adaptation/org.jetbrains.skiko.skiko"), "org.jetbrains.skiko:skiko", "native")
val generation = rootDir.resolve("../../..").canonicalFile
val publishKar = providers.gradleProperty("rachel.adaptation.publish").orNull == "true"

if (publishKar) kotlin.publishing.publicationFormat.set(KotlinPublicationFormat.KOTLIN_ARCHIVE)
val dokkaBuild = providers.gradleProperty("rachel.dokka").orNull == "true"
if (dokkaBuild) layout.buildDirectory.set(generation.resolve("build/dokka/skiko"))
allprojects {
    tasks.configureEach { inputs.property("rachel.native.generation", generation.name) }
    plugins.withId("org.jetbrains.kotlin.multiplatform") {
        pluginManager.apply(NativeForwardDeclarationsIdePlugin::class.java)
        apply(plugin = "love.yinlin.native-vendor-diagnostics")
    }
}

extensions.extraProperties["rachel.skiko.configure"] = { context: SkikoProjectContext ->
    project.group = "org.jetbrains.skiko"
    extensions.configure<KotlinMultiplatformExtension> {
        if (supportNativeWindows) context.configureNativeTarget(OS.Windows, Arch.X64, mingwX64())
    }
}

apply(from = layout.projectDirectory.file("rachel-upstream.gradle.kts"))

kotlin.sourceSets.findByName("awtTest")?.dependencies {
    implementation(libs.kotlinx.benchmark.runtime)
}

if (publishKar) {
    publishing.repositories.maven {
        name = "AdaptationRelease"
        url = uri(generation.resolve("build/kar-host/skiko"))
    }
    publishing.publications.withType<MavenPublication>().configureEach {
        groupId = "love.yinlin.adaptation.native.org.jetbrains.skiko"
        version = gradle.extensions.extraProperties.get("rachel.adaptation.native.version") as String
    }
}

if (dokkaBuild || (publishKar && HostManager.host.name == "macos_arm64")) {
    apply(plugin = "love.yinlin.native-dokka")
    extensions.configure<DokkaExtension> {
        modulePath.set("native-compose/skiko")
        dokkaPublications.named("html") { moduleName.set("Native Compose Skiko") }
    }
}

// Configure source roots after upstream has registered every platform task.
extensions.configure<KotlinMultiplatformExtension> {
    val compilerProfile = Properties().apply {
        nativeComposeDirectory.parentFile.resolve("gradle.properties").inputStream().use(::load)
    }
    compilerOptions.freeCompilerArgs.addAll(compilerProfile.getProperty("rachel.kotlin.compilerArgs").split(','))
    val upstreamNative = sourceSets.getByName("nativeMain")
    val upstreamNativeSources = upstreamNative.kotlin.srcDirs
    upstreamNative.kotlin.setSrcDirs(emptyList<File>())
    val desktop = sourceSets.maybeCreate("nativeDesktopMain").apply {
        dependsOn(upstreamNative)
        // NativePointer and its upstream callers must be compiled in the same fragment.
        kotlin.srcDirs(upstreamNativeSources)
    }
    sourceSets.configureEach {
        // Cocoa forward declarations belong to the macOS platform fragment.
        // macosArm64 is the only supported macOS target; use its leaf as the source root.
        if (name == "macosMain") kotlin.setSrcDirs(emptyList<String>())
        else {
            val directory = adaptationDirectory.resolve("src/${if (name == "macosArm64Main") "macosMain" else name}/kotlin")
            if (name == "macosArm64Main") kotlin.srcDir(project.file("src/macosMain/kotlin"))
            if (directory.isDirectory) kotlin.srcDir(directory)
            if (name in setOf("windowsMain", "linuxMain", "macosArm64Main")) dependsOn(desktop)
        }
    }
}

tasks.withType<CompileSkikoCppTask>().configureEach {
    val platformSourceSet = when {
        name.contains("Windows") -> "windowsMain"
        name.contains("Linux") -> "linuxMain"
        else -> "macosMain"
    }
    for (sourceSet in listOf("nativeDesktopMain", platformSourceSet)) {
        val directory = adaptationDirectory.resolve("src/$sourceSet/cpp")
        if (directory.isDirectory) {
            sourceRoots.add(layout.dir(provider { directory }))
            includeHeadersNonRecursive(directory)
        }
    }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    if (name == "sourcesJar" || name.endsWith("SourcesJar")) {
        from(adaptationDirectory.resolve("src")) {
            include("**/*.cc", "**/*.cpp", "**/*.h", "**/*.hh")
            into("native-sources")
        }
    }
}

// SDL belongs to the Native producer. Consumers receive its bindings, static
// archive and portable system dependencies through this module's publication.
apply(from = nativeComposeDirectory.parentFile.resolve("build-logic/repository-conventions/gradle/native-compose/skiko-library-tests.gradle.kts"))
val sdlHost = HostManager.host.name
val sdlArchive = if (sdlHost == "mingw_x64") "SDL3-static.lib" else "libSDL3.a"
apply(from = nativeComposeDirectory.parentFile.resolve("build-logic/repository-conventions/gradle/native-compose/sdl-sdk.gradle.kts"))
val prepareSdl = tasks.named("prepareSdlStatic")
val sdlSdk = extensions.extraProperties["rachel.sdl.sdk"] as File

if (sdlHost == "mingw_x64" && !dokkaBuild) {
    tasks.named<StripCoffDirectivesTask>("stripCoffDirectivesWindowsX64") {
        dependsOn(prepareSdl)
        inputLibraries.add(sdlSdk.resolve("lib/$sdlArchive"))
    }
}

kotlin.targets.withType<KotlinNativeTarget>().configureEach {
    // Published Native libraries retain the identity referenced by official precompiled KLIBs.
    compilations.getByName("main").compileTaskProvider.configure {
        compilerOptions.moduleName.set("org.jetbrains.skiko:skiko")
    }
    val isHost = konanTarget == HostManager.host
    if (isHost) {
        val targetPublication = name
        publishing.publications.withType<MavenPublication>().configureEach {
            if (name == if (publishKar) "kotlinMultiplatform" else targetPublication) {
                artifact(generation.resolve("icu/workspace/text/icudtl.dat")) {
                    classifier = "icudtl-text"
                    extension = "dat"
                }
                artifact(generation.resolve("icu/workspace/icudtl.dat")) {
                    classifier = "icudtl"
                    extension = "dat"
                }
                artifact(generation.resolve("icu/workspace/icu-LICENSE.txt")) {
                    classifier = "icu-license"
                    extension = "txt"
                }
            }
        }
    }
    val sdlLibraryDirectory = if (sdlHost == "mingw_x64") layout.buildDirectory.dir("nativeBridges/strippedCoff/windows-x64").get().asFile else sdlSdk.resolve("lib")
    val output = layout.buildDirectory.file("cinterop/sdl-$name.def")
    val definition = adaptationDirectory.resolve("src/nativeDesktopMain/cinterop/sdl.def")
    val writeDefinition = tasks.register("writeSdlDef${name.replaceFirstChar(Char::uppercase)}") {
        if (!dokkaBuild) dependsOn(prepareSdl)
        inputs.file(definition)
        inputs.property("dokkaBuild", dokkaBuild)
        if (isHost && !dokkaBuild) {
            inputs.file(sdlSdk.resolve("rachel-sdl.json"))
            if (sdlHost == "mingw_x64") dependsOn("stripCoffDirectivesWindowsX64")
        }
        outputs.file(output)
        doLast {
            val header = if (isHost && !dokkaBuild) {
                val profile = JsonSlurper().parse(sdlSdk.resolve("rachel-sdl.json")) as Map<*, *>
                val options = (profile["linkerOpts"] as List<*>).joinToString(" ")
                "staticLibraries = $sdlArchive\nlinkerOpts = $options\n"
            }
            else ""
            val file = output.get().asFile
            file.parentFile.mkdirs()
            file.writeText(definition.readText().replace("\r\n", "\n").replace("---\n", header + "---\n"))
        }
    }
    val interop = compilations.getByName("main").cinterops.create("sdl") {
        definitionFile.set(output)
        includeDirs(generation.resolve("sdl/source/include"))
        if (isHost && !dokkaBuild) extraOpts("-libraryPath", sdlLibraryDirectory.invariantSeparatorsPath)
    }
    tasks.named(interop.interopProcessingTaskName).configure {
        dependsOn(writeDefinition)
        if (isHost && !dokkaBuild) inputs.file(sdlSdk.resolve("lib/$sdlArchive"))
    }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    if (name == "sourcesJar" || name.endsWith("SourcesJar")) {
        dependsOn(prepareSdl)
        from(adaptationDirectory.resolve("src/nativeDesktopMain/cinterop")) { into("nativeDesktopMain/cinterop") }
        from(generation.resolve("sdl/source/LICENSE.txt")) {
            into("META-INF/licenses")
            rename { "SDL.txt" }
        }
        from(generation.resolve("icu/workspace/icu-LICENSE.txt")) {
            into("META-INF/licenses")
            rename { "ICU.txt" }
        }
        from(generation.resolve("metadata/icu.json")) { into("META-INF/provenance") }
    }
}
