import love.yinlin.gradle.ExportLib

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.composeMultiplatform,
        libs.plugins.composeCompiler,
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
                    projects.ylcsModule.foundation.archive,
                    ExportLib,
                    projects.ylcsModule.compose.image.standard,
                )
            }

            commonTest {
                lib(libs.test)
            }

            androidMain(commonMain)

            iosMain(commonMain)

            harmonyMain(commonMain) {
                lib(projects.ylcsModule.compose.components.media)
            }

            pcMain(commonMain) {
                lib(projects.ylcsModule.compose.components.media)
            }

            desktopMain(pcMain)

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            windowsMain(pcMain)

            linuxMain(pcMain)

            macosMain(pcMain)
        }
    }
}
