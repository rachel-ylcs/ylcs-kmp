import kotlinx.benchmark.gradle.BenchmarksExtension
import love.yinlin.gradle.useDesktopNativeRuntimeForJvmExec
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsExec
import org.jetbrains.kotlin.konan.target.HostManager

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
        libs.plugins.kotlinxBenchmark,
        libs.plugins.composeMultiplatform,
        libs.plugins.composeCompiler,
    )
    id("ylcs.benchmark")
}

rachel {
    multiplatform {
        iosTarget = false
        webBrowser = false
        webNodeJs = true

        sources {
            commonMain { lib(libs.kotlinx.benchmark.runtime) }
        }

        kotlin {
            // The host benchmarks also run when Native Compose is disabled.
            when (HostManager.host.name) {
                "mingw_x64" -> mingwX64()
                "linux_x64" -> linuxX64()
                "macos_arm64" -> macosArm64()
                else -> Unit
            }
        }

        actions {
            tasks.register("jvmBenchmark") {
                group = "benchmark"
                description = "Run the desktop JVM benchmarks"
                dependsOn("desktopBenchmark")
            }
        }
    }
}

kotlin.sourceSets.named("desktopMain") {
    resources.srcDir(project(":ylcs-module:compose:image:view").layout.projectDirectory.dir("src/desktopTest/resources"))
}

useDesktopNativeRuntimeForJvmExec { task ->
    task.startsWith("desktop") && task.endsWith("Benchmark")
}

val wasmSkikoPreload = layout.projectDirectory.file("gradle/skiko-node-preload.mjs")
tasks.withType<NodeJsExec>().configureEach {
    if (name.startsWith("wasmJs") && name.endsWith("Benchmark")) {
        inputs.file(wasmSkikoPreload)
        nodeArgs.add("--import=${wasmSkikoPreload.asFile.toURI().toASCIIString()}")
    }
}

benchmarks {
    module(
        projects.ylcsModule.core,
        projects.ylcsModule.cs.mysqlClient,
        projects.ylcsModule.cs.redisClient,
        projects.ylcsModule.foundation.checksum,
        projects.ylcsModule.foundation.digest,
        projects.ylcsModule.foundation.compression,
        projects.ylcsModule.foundation.archive,
        projects.ylcsModule.foundation.filesystem,
        projects.ylcsModule.foundation.cryptography,
        projects.ylcsModule.foundation.text.fts,
        projects.ylcsModule.foundation.text.diff,
        projects.ylcsModule.foundation.text.semver,
        projects.ylcsModule.foundation.structure.priorityQueue,
        projects.ylcsModule.foundation.structure.unionFind,
        projects.ylcsModule.foundation.structure.ringBuffer,
        projects.ylcsModule.foundation.structure.lruMap,
        projects.ylcsModule.foundation.structure.multiMap,
        projects.ylcsModule.foundation.structure.bitSet,
        projects.ylcsModule.foundation.structure.bloomFilter,
        projects.ylcsModule.foundation.structure.dependencyGraph,
        projects.ylcsModule.foundation.parser.arguments,
        projects.ylcsModule.foundation.parser.properties,
        projects.ylcsModule.foundation.parser.ini,
        projects.ylcsModule.foundation.parser.csv,
        projects.ylcsModule.foundation.parser.lrc,
        projects.ylcsModule.foundation.parser.markdown,
        projects.ylcsModule.foundation.parser.toml,
        projects.ylcsModule.foundation.parser.yaml,
        projects.ylcsModule.foundation.parser.xml,
        projects.ylcsModule.foundation.parser.svg,
    )
    compose(
        projects.ylcsModule.compose.core,
        projects.ylcsModule.compose.components.dataTable,
        projects.ylcsModule.compose.components.logOutput,
    )
    module(
        projects.ylcsModule.compose.image.view,
        projects.ylcsModule.compose.image.ico,
        projects.ylcsModule.compose.image.animatedRaster,
        projects.ylcsModule.compose.image.livePhoto,
        projects.ylcsModule.compose.image.network,
        projects.ylcsModule.compose.image.loader,
        projects.ylcsModule.foundation.network,
        projects.ylcsModule.compose.components.media,
        web = false,
        native = false,
    )

    profile {
        warmups = 3
        iterations = 5
        iterationTime = 1
        iterationTimeUnit = "s"
    }

    smoke {
        warmups = 1
        iterations = 3
        iterationTime = 200
        iterationTimeUnit = "ms"
    }
}

configure<BenchmarksExtension> {
    configurations.register("parsers") {
        include("(^|[.])(PropertiesBenchmark|IniBenchmark|CsvBenchmark|SvgBenchmark|XmlBenchmark)[.][^.]+$")
        warmups = 3
        iterations = 5
        iterationTime = 300
        iterationTimeUnit = "ms"
    }

    configurations.register("foundation") {
        include("(^|[.])(CompressionBenchmark|CipherBenchmark|ArchiveBenchmark)[.][^.]+$")
        warmups = 2
        iterations = 4
        iterationTime = 250
        iterationTimeUnit = "ms"
    }
}
