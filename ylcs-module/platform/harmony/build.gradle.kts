plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.mavenPublish,
        libs.plugins.dokka,
    )
}

rachel {
    multiplatform {
        iosTarget = false
        desktopTarget = false
        webTarget = false
        harmonyTarget = true

        sources {
            harmonyMain(commonMain) {
                lib(
                    libs.kotlinx.coroutines,
                    libs.kotlinx.io,
                )
            }
        }
    }
}
