@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
@file:OptIn(org.jetbrains.kotlin.gradle.InternalKotlinGradlePluginApi::class)

import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.configureOrCreate
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.NATIVE_COMPILER_PLUGIN_CLASSPATH_CONFIGURATION_NAME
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
        classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$kotlin")
        classpath(files(workspace.resolve("kotlin-native-utils.jar")))
    }
}

plugins { idea }

val workspace = gradle.extensions.extraProperties.get("rachel.harmony.workspace") as File
val konanData = gradle.extensions.extraProperties.get("rachel.harmony.konanData") as File
val mirror = gradle.extensions.extraProperties.get("rachel.harmony.mirror") as? String
val kotlinVersion = gradle.extensions.extraProperties.get("rachel.harmony.kotlin") as String
@Suppress("UNCHECKED_CAST")
val ports = gradle.extensions.extraProperties.get("rachel.harmony.modules") as Map<String, String>
@Suppress("UNCHECKED_CAST")
val androidx = gradle.extensions.extraProperties.get("rachel.harmony.androidx") as Map<String, String>
val ktorVersion = gradle.extensions.extraProperties.get("rachel.harmony.ktor") as String
val ktorDependencies = mapOf(
    "ktor-io" to listOf("kotlinx-io-core"),
    "ktor-utils" to listOf("ktor-io", "kotlinx-serialization-core"),
    "ktor-http" to listOf("ktor-utils", "kotlinx-serialization-core"),
    "ktor-http-cio" to listOf("ktor-http", "ktor-io"),
    "ktor-network" to listOf("ktor-utils"),
    "ktor-network-tls" to listOf("ktor-http", "ktor-network", "ktor-utils"),
    "ktor-events" to listOf("ktor-utils"),
    "ktor-sse" to listOf("ktor-utils"),
    "ktor-websockets" to listOf("ktor-http", "ktor-utils"),
    "ktor-serialization" to listOf("ktor-websockets"),
    "ktor-websocket-serialization" to listOf("ktor-serialization"),
    "ktor-openapi-schema" to listOf("ktor-http", "ktor-io", "kotlinx-datetime", "kotlinx-serialization-core", "kotlinx-serialization-json"),
    "ktor-serialization-kotlinx" to listOf("ktor-openapi-schema", "ktor-serialization", "kotlinx-serialization-core"),
    "ktor-serialization-kotlinx-json" to listOf("ktor-serialization-kotlinx", "kotlinx-serialization-json", "kotlinx-serialization-json-io"),
    "ktor-client-core" to listOf("ktor-events", "ktor-http", "ktor-http-cio", "ktor-sse", "ktor-websocket-serialization"),
    "ktor-client-cio" to listOf("ktor-client-core", "ktor-http-cio", "ktor-network-tls", "ktor-websockets"),
    "ktor-client-content-negotiation" to listOf("ktor-client-core", "ktor-serialization"),
    "ktor-client-encoding" to listOf("ktor-client-core"),
    "ktor-client-websockets" to listOf("ktor-client-core")
)
val ktorInterops = mapOf(
    "ktor-io" to ("mutex" to "posix/interop/mutex.def"),
    "ktor-utils" to ("threadUtils" to "nix/interop/threadUtils.def"),
    "ktor-network" to ("network" to "nix/interop/network.def")
)
val androidxDependencies = mapOf(
    "collection" to listOf("annotation"),
    "graphics-shapes" to listOf("annotation", "collection"),
    "window-core" to listOf("annotation"),
    "lifecycle-common" to listOf("annotation", "atomicfu", "kotlinx-coroutines-core"),
    "lifecycle-runtime" to listOf("annotation", "collection", "lifecycle-common"),
    "lifecycle-viewmodel" to listOf("annotation", "collection", "atomicfu", "kotlinx-coroutines-core"),
    "savedstate" to listOf("annotation", "collection", "lifecycle-common", "atomicfu", "kotlinx-coroutines-core", "kotlinx-serialization-core"),
    "lifecycle-viewmodel-savedstate" to listOf("annotation", "collection", "lifecycle-common", "lifecycle-viewmodel", "savedstate", "kotlinx-coroutines-core", "kotlinx-serialization-core"),
    "navigationevent" to listOf("annotation", "collection", "runtime-annotation", "atomicfu", "kotlinx-coroutines-core"),
    "compose-runtime" to listOf("annotation", "collection", "runtime-annotation", "atomicfu", "kotlinx-coroutines-core"),
    "runtime-retain" to listOf("collection", "compose-runtime", "atomicfu", "kotlinx-coroutines-core"),
    "runtime-saveable" to listOf("collection", "compose-runtime", "lifecycle-runtime-compose", "savedstate-compose"),
    "lifecycle-runtime-compose" to listOf("annotation", "compose-runtime", "lifecycle-runtime", "kotlinx-coroutines-core"),
    "lifecycle-viewmodel-compose" to listOf("annotation", "compose-runtime", "runtime-saveable", "lifecycle-common", "lifecycle-runtime-compose",
        "lifecycle-viewmodel", "lifecycle-viewmodel-savedstate", "kotlinx-serialization-core"),
    "savedstate-compose" to listOf("compose-runtime", "savedstate"),
    "navigationevent-compose" to listOf("compose-runtime", "navigationevent"),
    "navigation3-runtime" to listOf("collection", "compose-runtime", "runtime-saveable", "savedstate", "savedstate-compose",
        "kotlinx-coroutines-core", "kotlinx-serialization-core"),
    "lifecycle-viewmodel-navigation3" to listOf("collection", "compose-runtime", "runtime-saveable", "lifecycle-viewmodel",
        "lifecycle-viewmodel-compose", "lifecycle-viewmodel-savedstate", "navigation3-runtime", "savedstate", "savedstate-compose")
)
val composeModules = setOf("compose-runtime", "runtime-saveable", "runtime-retain", "lifecycle-runtime-compose", "lifecycle-viewmodel-compose",
    "savedstate-compose", "navigationevent-compose", "navigation3-runtime", "lifecycle-viewmodel-navigation3", "application")
val composeRuntimeAliases = mapOf("runtime" to "compose-runtime", "runtime-saveable" to "runtime-saveable")
val composeUiModules = ports.filterValues { it.startsWith("org.jetbrains.compose.ui:") }
val sourceSetsByModule = mapOf(
    "ui-util" to listOf("nonJvmMain"),
    "ui-geometry" to emptyList(),
    "ui-unit" to listOf("nonAndroidMain", "nonJvmMain"),
    "ui-graphics" to listOf("nonAndroidMain", "skikoMain", "nonJvmMain"),
    "ui-text" to listOf("nonAndroidMain", "nonJvmMain", "nativeMain"),
    "ui-skiko" to listOf("nonAndroidMain", "nonAndroidExcludingWebMain", "nonJvmMain", "nativeMain"),
    "ui-backhandler" to listOf("jbMain"),
    "ui" to listOf("skikoMain", "nonJvmMain", "nativeMain")
)
val apiDependencies = mapOf(
    "ui-unit" to listOf("ui-geometry"),
    "ui-graphics" to listOf("ui-unit", "skiko"),
    "ui-text" to listOf("ui-graphics", "ui-unit"),
    "ui-skiko" to listOf("ui-graphics", "ui-text", "skiko"),
    "ui" to listOf("ui-geometry", "ui-graphics", "ui-text", "ui-unit", "ui-util", "ui-skiko",
        "skiko", "runtime-retain", "runtime-saveable", "lifecycle-runtime-compose", "savedstate-compose")
)
val implementationDependencies = mapOf(
    "ui-geometry" to listOf("ui-util"),
    "ui-unit" to listOf("ui-util"),
    "ui-graphics" to listOf("ui-util"),
    "ui-text" to listOf("ui-util", "runtime-saveable", "skiko"),
    "ui-skiko" to listOf("ui-util"),
    "ui-backhandler" to listOf("ui-util", "navigationevent-compose"),
    "ui" to listOf("ui-backhandler", "lifecycle-viewmodel-compose", "lifecycle-viewmodel-savedstate", "navigationevent-compose")
)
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
    if (name in composeModules || name in composeUiModules) apply(plugin = "org.jetbrains.kotlin.plugin.compose")
    val coordinate = ports[name]
    val androidxVersion = coordinate?.let(androidx::get)
    val ktor = coordinate?.startsWith("io.ktor:") == true
    if (ktor) {
        version = ktorVersion
        apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
    }
    if (androidxVersion != null) {
        version = androidxVersion
        if (name in setOf("savedstate", "lifecycle-viewmodel-savedstate", "navigation3-runtime")) apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
        if (name == "lifecycle-common") {
            dependencies.add(NATIVE_COMPILER_PLUGIN_CLASSPATH_CONFIGURATION_NAME,
                "org.jetbrains.kotlin:kotlin-atomicfu-compiler-plugin-embeddable:$kotlinVersion")
        }
    }
    repositories {
        mirror?.let { maven("$it/central") }
        mavenCentral()
    }

    configurations.configureEach {
        resolutionStrategy.dependencySubstitution {
            ports.forEach { (name, coordinate) ->
                substitute(module(coordinate)).using(project(":$name"))
            }
            composeRuntimeAliases.forEach { (artifact, name) ->
                substitute(module("org.jetbrains.compose.runtime:$artifact")).using(project(":$name"))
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
        if (ktor) {
            compilerOptions {
                freeCompilerArgs.add("-Xexpect-actual-classes")
                optIn.addAll("kotlinx.cinterop.ExperimentalForeignApi", "kotlin.experimental.ExperimentalNativeApi")
            }
            val commonMain = sourceSets.getByName("commonMain") {
                kotlin.srcDir(file("common/src"))
                dependencies {
                    api(project(":kotlinx-coroutines-core"))
                    implementation(project(":atomicfu"))
                    ktorDependencies.getValue(project.name).forEach { api(project(":$it")) }
                }
            }
            var parent = commonMain
            for (sourceSet in listOf("nonJvm", "jvmAndPosix", "posix", "nix", "nonDarwinPosix", "linux")) {
                val source = file("$sourceSet/src")
                if (source.isDirectory) {
                    parent = sourceSets.create("${sourceSet}Main") {
                        dependsOn(parent)
                        kotlin.srcDir(source)
                        if (project.name == "ktor-utils" && sourceSet == "posix") {
                            kotlin.exclude("io/ktor/util/ContentEncodersNative.kt")
                        }
                        if (project.name == "ktor-network-tls" && sourceSet == "nonJvm") {
                            kotlin.exclude("io/ktor/network/tls/TLSClientSession.nonJvm.kt", "io/ktor/network/tls/TLSConfig.nonJvm.kt",
                                "io/ktor/network/tls/TLSConfigBuilder.nonJvm.kt")
                        }
                    }
                }
            }
            harmonyMain.dependsOn(parent)
            harmonyMain.kotlin.srcDir(rootDir.parentFile.resolve("adaptation/io.ktor_$name/src/harmonyMain/kotlin"))
            ktorInterops[name]?.let { (interop, definition) ->
                target.compilations.getByName("main").cinterops.create(interop) {
                    definitionFile.set(file(definition))
                }
            }
        }
        if (androidxVersion != null) {
            compilerOptions {
                freeCompilerArgs.add("-Xexpect-actual-classes")
                optIn.add("kotlin.contracts.ExperimentalContracts")
                if (name == "collection") optIn.add("kotlinx.cinterop.ExperimentalForeignApi")
                if (name == "lifecycle-runtime") optIn.add("kotlin.experimental.ExperimentalNativeApi")
            }
            val commonMain = sourceSets.getByName("commonMain") {
                kotlin.srcDir(file("commonMain"))
                dependencies {
                    androidxDependencies[project.name].orEmpty().forEach { api(project(":$it")) }
                }
            }
            var parent = commonMain
            for (sourceSet in listOf("nonJvmMain", "nonAndroidMain", "nativeMain", "unixMain")) {
                val source = file(sourceSet)
                if (source.isDirectory) {
                    parent = sourceSets.create(sourceSet) {
                        dependsOn(parent)
                        kotlin.srcDir(source)
                        if (project.name == "lifecycle-runtime" && sourceSet == "nativeMain") {
                            kotlin.exclude("androidx/lifecycle/LifecycleRegistry.native.kt", "androidx/lifecycle/MainDispatcherChecker.native.kt")
                        }
                    }
                }
            }
            harmonyMain.dependsOn(parent)
            harmonyMain.kotlin.srcDir(rootDir.parentFile.resolve("adaptation/${checkNotNull(coordinate).replace(':', '_')}/src/harmonyMain/kotlin"))
            if (name == "collection") harmonyMain.kotlin.srcDir(file("linuxMain"))
        }
        if (name in composeUiModules) {
            val module = project.name
            version = gradle.extensions.extraProperties.get("rachel.harmony.cmp") as String
            compilerOptions {
                freeCompilerArgs.addAll("-Xexpect-actual-classes", "-Xcollection-literals")
                optIn.addAll("androidx.compose.ui.ExperimentalComposeUiApi", "androidx.compose.ui.InternalComposeUiApi",
                    "kotlin.contracts.ExperimentalContracts")
                if (module in setOf("ui", "ui-graphics", "ui-text", "ui-skiko")) optIn.add("androidx.compose.ui.graphics.ExperimentalGraphicsApi")
                if (module in setOf("ui", "ui-text", "ui-skiko")) optIn.add("androidx.compose.ui.text.ExperimentalTextApi")
            }
            var upstream = sourceSets.getByName("commonMain") {
                dependencies {
                    for (name in apiDependencies[module].orEmpty()) api(project(":$name"))
                    for (name in listOf("compose-runtime", "annotation", "collection", "atomicfu", "kotlinx-coroutines-core") +
                        implementationDependencies[module].orEmpty()) implementation(project(":$name"))
                }
            }
            for (name in sourceSetsByModule.getValue(module)) {
                val source = file("src/$name/kotlin")
                check(source.isDirectory) { "Missing Compose source set for $module at $source" }
                upstream = sourceSets.create(name) {
                    dependsOn(upstream)
                    kotlin.srcDir(source)
                }
            }
            sourceSets.getByName("harmonyMain") {
                dependsOn(upstream)
                kotlin.srcDir(rootDir.parentFile.resolve("adaptation/org.jetbrains.compose.ui_$module/src/harmonyMain/kotlin"))
            }
        }
        target.compilations.getByName("main").defaultSourceSet.dependsOn(harmonyMain)
    }

    tasks.withType<KotlinNativeCompile>().configureEach {
        compilerOptions.freeCompilerArgs.add("-Xkonan-data-dir=${konanData.invariantSeparatorsPath}")
    }
    tasks.withType<KotlinNativeLink>().configureEach {
        toolOptions.freeCompilerArgs.add("-Xkonan-data-dir=${konanData.invariantSeparatorsPath}")
    }

    if (coordinate != null) {
        // Only the isolated verification build substitutes the public Maven coordinates.
        group = "love.yinlin.harmony.port"
        tasks.named<KotlinNativeCompile>("compileKotlinOhosArm64") {
            compilerOptions.moduleName.set(coordinate)
        }
    }
}
