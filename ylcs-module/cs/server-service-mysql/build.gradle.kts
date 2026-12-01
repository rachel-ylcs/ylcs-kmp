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
                    libs.jetbrains.annotation,
                    libs.sqlx4k,
                    projects.ylcsModule.cs.serverEngine,
                )
            }
        }
    }
}
