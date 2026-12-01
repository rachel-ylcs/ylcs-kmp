@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.kotlin.gradle.InternalKotlinGradlePluginApi::class)

import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.configureOrCreate
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.android.internal.InternalKotlinTargetPreset
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink

buildscript {
    val kotlin = gradle.extensions.extraProperties.get("rachel.harmony.kotlin") as String
    val workspace = gradle.extensions.extraProperties.get("rachel.harmony.workspace") as File
    val mirror = gradle.extensions.extraProperties.get("rachel.harmony.mirror") as? String
    repositories {
        mirror?.let { maven("$it/central") }
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:$kotlin") {
            exclude(group = "org.jetbrains.kotlin", module = "kotlin-native-utils")
        }
        classpath("org.jetbrains.kotlin:kotlin-serialization:$kotlin")
        classpath(files(workspace.resolve("kotlin-native-utils.jar")))
    }
}

plugins { idea }

val workspace = gradle.extensions.extraProperties.get("rachel.harmony.workspace") as File
val konanData = gradle.extensions.extraProperties.get("rachel.harmony.konanData") as File
val mirror = gradle.extensions.extraProperties.get("rachel.harmony.mirror") as? String
@Suppress("UNCHECKED_CAST")
val ports = gradle.extensions.extraProperties.get("rachel.harmony.modules") as List<String>
val harmonyBuild = rootDir.parentFile.resolve("build/verification")
layout.buildDirectory.set(harmonyBuild)
idea.module {
    excludeDirs.addAll(files(".gradle", ".kotlin", "hap").files)
}

subprojects {
    layout.buildDirectory.set(harmonyBuild.resolve(name))
    extra["kotlin.native.home"] = workspace.resolve("dist").absolutePath
    extra["kotlin.mpp.applyDefaultHierarchyTemplate"] = "false"
    apply(plugin = "org.jetbrains.kotlin.multiplatform")
    repositories {
        mirror?.let { maven("$it/central") }
        mavenCentral()
    }

    configurations.configureEach {
        resolutionStrategy.dependencySubstitution {
            ports.forEach {
                substitute(module("org.jetbrains.kotlinx:$it")).using(project(":$it"))
            }
        }
    }

    extensions.configure<KotlinMultiplatformExtension> {
        // The patched Native utilities add the real OHOS preset to this isolated KGP.
        @Suppress("UNCHECKED_CAST")
        val preset = presetFunctions.presets.getByName("ohosArm64") as InternalKotlinTargetPreset<KotlinNativeTarget>
        val target = presetFunctions.configureOrCreate("ohosArm64", preset, project)
        target.compilations.configureEach {
            cinterops.configureEach { extraOpts("-Xkonan-data-dir", konanData.invariantSeparatorsPath) }
        }
        val harmonyMain = sourceSets.create("harmonyMain") {
            dependsOn(sourceSets.getByName("commonMain"))
        }
        target.compilations.getByName("main").defaultSourceSet.dependsOn(harmonyMain)
    }

    tasks.withType<KotlinNativeCompile>().configureEach {
        compilerOptions.freeCompilerArgs.add("-Xkonan-data-dir=${konanData.invariantSeparatorsPath}")
    }
    tasks.withType<KotlinNativeLink>().configureEach {
        toolOptions.freeCompilerArgs.add("-Xkonan-data-dir=${konanData.invariantSeparatorsPath}")
    }

    if (name in ports) {
        // Only the isolated verification build substitutes the public Maven coordinates.
        group = "love.yinlin.harmony.port"
        tasks.named<KotlinNativeCompile>("compileKotlinOhosArm64") {
            compilerOptions.moduleName.set("org.jetbrains.kotlinx:${project.name}")
        }
    }
}
