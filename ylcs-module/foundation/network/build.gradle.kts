import love.yinlin.gradle.ExportLib

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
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
                    libs.ktor.json,
                    libs.ktor.client.negotiation,
                    libs.ktor.client.encoding,
                    libs.ktor.client.websockets,

                    projects.ylcsModule.foundation.compression,
                    ExportLib,
                    libs.ktor.client,
                    projects.ylcsModule.foundation.filesystem,
                )
            }

            androidMain(commonMain) {
                lib(libs.ktor.okhttp)
            }

            appleMain(commonMain) {
                lib(libs.ktor.apple)
            }

            iosMain(appleMain)

            desktopMain(commonMain) {
                lib(libs.ktor.okhttp)
            }

            windowsMain {
                lib(libs.ktor.windows)
            }

            val cioMain by create(commonMain) {
                lib(libs.ktor.cio)
            }

            linuxMain(cioMain)

            harmonyMain(cioMain)

            macosMain(appleMain)

            webMain(commonMain) {
                lib(libs.ktor.js)
            }

            jsMain(webMain)

            wasmJsMain(webMain)
        }
    }
}
