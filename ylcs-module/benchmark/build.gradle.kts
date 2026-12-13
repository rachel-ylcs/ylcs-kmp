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
    module(projects.ylcsModule.foundation.compression)
    module(projects.ylcsModule.foundation.cryptography)
    module(projects.ylcsModule.foundation.fts)
    module(projects.ylcsModule.foundation.parser.arguments)
    module(projects.ylcsModule.foundation.parser.lrc)
    module(projects.ylcsModule.foundation.parser.markdown)
    module(projects.ylcsModule.foundation.parser.toml)
    module(projects.ylcsModule.foundation.parser.yaml)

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
