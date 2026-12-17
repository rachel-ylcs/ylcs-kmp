import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsExec

plugins {
    install(
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinxBenchmark,
        libs.plugins.composeMultiplatform,
        libs.plugins.composeCompiler,
    )
    id("ylcs.benchmark")
}

kotlin {
    jvmToolchain(25)
    sourceSets.commonMain.dependencies {
        implementation(libs.kotlinx.benchmark.runtime)
    }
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
        projects.ylcsModule.foundation.compression,
        projects.ylcsModule.foundation.cryptography,
        projects.ylcsModule.foundation.fts,
        projects.ylcsModule.foundation.parser.arguments,
        projects.ylcsModule.foundation.parser.lrc,
        projects.ylcsModule.foundation.parser.markdown,
        projects.ylcsModule.foundation.parser.toml,
        projects.ylcsModule.foundation.parser.yaml,
    )
    compose(
        projects.ylcsModule.compose.core,
        projects.ylcsModule.compose.components.dataTable,
        projects.ylcsModule.compose.components.logOutput,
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
