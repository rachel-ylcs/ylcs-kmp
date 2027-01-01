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
                    ExportLib,
                    projects.ylcsModule.core,
                )
            }

            androidMain(commonMain) {
                lib(
                    ExportLib,
                    libs.androidx.activity,
                )
            }

            iosMain(commonMain)

            harmonyMain(commonMain) {
                lib(
                    ExportLib,
                    projects.ylcsModule.platform.native.harmony.napi,
                )
            }

            desktopMain(commonMain)

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            nativeDesktopMain(commonMain)
        }
    }
}
