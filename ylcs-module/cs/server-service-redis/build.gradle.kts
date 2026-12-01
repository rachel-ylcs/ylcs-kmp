plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
        libs.plugins.mavenPublish,
        libs.plugins.dokka,
    )
}

rachel {
    nativeLibrary {
        nativeDesktopTarget = true

        sources {
            nativeDesktopMain(commonMain) {
                lib(
                    libs.rethis,
                    projects.ylcsModule.cs.serverEngine,
                )
            }
        }
    }
}
