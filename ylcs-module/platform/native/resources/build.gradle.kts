plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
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
