import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.konan.target.HostManager

buildscript {
    val kar = gradle.extensions.extraProperties
    val kotlinVersion = kar.get("kar.kotlin") as String
    val harmony = kar.get("kar.platform") == "harmony"
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:$kotlinVersion")
        if (harmony) {
            val workspace = kar.get("rachel.harmony.workspace") as File
            classpath(files(workspace.resolve("kotlin-native-utils.jar")))
        }
        classpath("org.jetbrains.dokka:dokka-gradle-plugin:${kar.get("kar.dokka")}")
    }
    if (harmony) {
        configurations.classpath {
            exclude(group = "org.jetbrains.kotlin", module = "kotlin-native-utils")
            exclude(group = "org.jetbrains.kotlin", module = "kotlin-konan-targets")
        }
    }
}

plugins {
    id("love.yinlin.native-bridge") apply false
    id("love.yinlin.harmony-bridge") apply false
}

val kar = gradle.extensions.extraProperties
val harmony = kar.get("kar.platform") == "harmony"
val workspace = kar.get("kar.workspace") as File
val localProject = kar.get("kar.localProject") as String

subprojects {
    layout.buildDirectory.set(workspace.resolve(name))
    if (path == localProject) return@subprojects
    if (harmony) apply(plugin = "love.yinlin.harmony-bridge")
    else if (name == "global-consumer") apply(plugin = "love.yinlin.native-bridge")

    apply(plugin = "org.jetbrains.kotlin.multiplatform")
    if (!harmony) extensions.configure<KotlinMultiplatformExtension> {
        when (HostManager.host.name) {
            "mingw_x64" -> mingwX64("host")
            "linux_x64" -> linuxX64("host")
            "macos_arm64" -> macosArm64("host")
            else -> error("Unsupported host for the desktop KAR probe: ${HostManager.host.name}")
        }
    }
}
