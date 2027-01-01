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

        interop {
            desktop {
                cpp("src/nativeDesktopMain/cpp")
            }
            harmony {
                sources("src/nativeDesktopMain/cpp")
            }
        }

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

            harmonyMain(commonMain)

            pcMain(commonMain)

            desktopMain(pcMain) {
                lib(projects.ylcsModule.platform.libloader)
            }

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            nativeDesktopMain(pcMain)

            windowsMain(nativeDesktopMain)

            linuxMain(nativeDesktopMain)

            macosMain(nativeDesktopMain)
        }
    }
}
