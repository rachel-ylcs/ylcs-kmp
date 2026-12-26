plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.androidLibrary,
        libs.plugins.mavenPublish,
        libs.plugins.dokka,
    )
}

rachel {
    multiplatform {
        nativeDesktopTarget = true
        harmonyTarget = true
        webNodeJs = true

        sources {
            commonMain {
                lib(
                    libs.ktor.network,
                    libs.kotlinx.coroutines
                )
            }

            commonTest {
                lib(
                    libs.test,
                    libs.kotlinx.coroutines.test
                )
            }

            val nonWindowsMain by create(commonMain)
            androidMain(nonWindowsMain)
            desktopMain(nonWindowsMain)
            appleMain(nonWindowsMain)
            iosMain(appleMain)
            macosMain(appleMain)
            linuxMain(nonWindowsMain)
            harmonyMain(nonWindowsMain)
            webMain(nonWindowsMain)
            jsMain(webMain)
            wasmJsMain(webMain)
        }
    }
}
