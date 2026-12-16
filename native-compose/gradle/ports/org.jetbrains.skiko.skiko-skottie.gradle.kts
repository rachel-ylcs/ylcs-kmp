import love.yinlin.adaptation.loadAdaptation
import org.jetbrains.dokka.gradle.DokkaExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinPublicationFormat
import org.jetbrains.kotlin.konan.target.HostManager
import org.jetbrains.skiko.build.configuration.configureNativeTarget
import org.jetbrains.skiko.build.configuration.nativeSymbolSourcesFor
import org.jetbrains.skiko.build.context.SkikoProjectContext
import org.jetbrains.skiko.build.context.supportNativeWindows
import org.jetbrains.skiko.build.utils.Arch
import org.jetbrains.skiko.build.utils.OS

plugins {
    kotlin("multiplatform")
    `maven-publish`
    signing
    id("org.gradle.crypto.checksum")
    id("love.yinlin.native-dokka") apply false
    id("love.yinlin.adaptation") apply false
}

val repository = buildFile.canonicalFile.parentFile.parentFile.parentFile.parentFile
loadAdaptation(repository.resolve("ylcs-adaptation/org.jetbrains.skiko.skiko-skottie"), "org.jetbrains.skiko:skiko-skottie", "native")
val publishKar = providers.gradleProperty("rachel.adaptation.publish").orNull == "true"
if (publishKar) kotlin.publishing.publicationFormat.set(KotlinPublicationFormat.KOTLIN_ARCHIVE)
val dokkaBuild = providers.gradleProperty("rachel.dokka").orNull == "true"
if (dokkaBuild) layout.buildDirectory.set(rootDir.resolve("../../../build/dokka/skottie").canonicalFile)

// Official Skottie supplies the shared bindings; register Windows before publication setup.
extensions.extraProperties["rachel.skiko.configure"] = { context: SkikoProjectContext ->
    project.group = "org.jetbrains.skiko"
    extensions.configure<KotlinMultiplatformExtension> {
        if (supportNativeWindows) {
            context.configureNativeTarget(OS.Windows, Arch.X64, mingwX64()) { os, arch, isSimulator ->
                context.nativeSymbolSourcesFor(os, arch, isSimulator).also {
                    project.dependencies.add(it.name, project.dependencies.project(mapOf("path" to ":")))
                }
            }
        }
    }
}
apply(from = layout.projectDirectory.file("rachel-upstream.gradle.kts"))

kotlin.sourceSets.findByName("awtTest")?.dependencies {
    implementation(libs.kotlinx.benchmark.runtime)
}

if (publishKar) {
    publishing.repositories.maven {
        name = "AdaptationRelease"
        url = uri(rootDir.resolve("../../../build/kar-host/skiko").canonicalFile)
    }
    publishing.publications.withType<MavenPublication>().configureEach {
        groupId = "love.yinlin.adaptation.native.org.jetbrains.skiko"
        version = gradle.extensions.extraProperties.get("rachel.adaptation.native.version") as String
    }
}

if (dokkaBuild || (publishKar && HostManager.host.name == "macos_arm64")) {
    apply(plugin = "love.yinlin.native-dokka")
    extensions.configure<DokkaExtension> {
        modulePath.set("native-compose/skottie")
        dokkaPublications.named("html") { moduleName.set("Native Compose Skottie") }
    }
}

kotlin.targets.withType<KotlinNativeTarget>().configureEach {
    compilations.getByName("main").compileTaskProvider.configure {
        compilerOptions.moduleName.set("org.jetbrains.skiko:skiko-skottie")
    }
}
