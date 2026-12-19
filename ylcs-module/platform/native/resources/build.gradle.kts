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
        nativeDesktopTarget = true
        desktopTarget = false
        webTarget = false
        harmonyTarget = true

        sources {
            nativeMain(commonMain)

            iosMain(nativeMain)

            nativeDesktopMain(nativeMain)

            harmonyMain(nativeMain)
        }
    }
}
