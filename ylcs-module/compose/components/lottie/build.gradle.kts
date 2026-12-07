import love.yinlin.gradle.ExportLib

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
        libs.plugins.composeMultiplatform,
        libs.plugins.composeCompiler,
        libs.plugins.nativeBridge,
        libs.plugins.androidLibrary,
        libs.plugins.mavenPublish,
        libs.plugins.dokka,
    )
}

rachel {
    multiplatform {
        nativeDesktopTarget = true
        harmonyTarget = true

        sources {
            commonMain {
                lib(
                    ExportLib,
                    projects.ylcsModule.compose.core,
                )
            }

            androidMain(commonMain) {
                lib(libs.lottie.android)
            }

            skikoMain(commonMain) {
                lib(libs.skiko.lottie)
            }

            iosMain(skikoMain)

            harmonyMain(skikoMain)

            desktopMain(skikoMain) {
                lib(libs.skiko.lottie.awt)
            }

            windowsMain(skikoMain)

            linuxMain(skikoMain)

            macosMain(skikoMain)

            jsMain(skikoMain)

            wasmJsMain(skikoMain)
        }
    }
}
