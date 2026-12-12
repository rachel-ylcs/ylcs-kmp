plugins {
    install(
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinxBenchmark,
    )
    id("ylcs.benchmark")
}

kotlin { jvmToolchain(25) }

benchmarks {
    module(projects.ylcsModule.core)

    profile {
        warmups = 3
        iterations = 5
        iterationTime = 1
        iterationTimeUnit = "s"
    }
}
