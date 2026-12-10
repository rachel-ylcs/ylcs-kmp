import love.yinlin.gradle.ExportLib

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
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
                    projects.ylcsModule.foundation.libloader,
                    libs.compose.resources,
                    ExportLib,
                    projects.ylcsModule.foundation.startup,
                    projects.ylcsModule.foundation.filesystem,
                    projects.ylcsModule.compose.ui,
                )
            }

            androidMain(commonMain) {
                lib(
                    ExportLib,
                    libs.androidx.activity.compose
                )
            }

            iosMain(commonMain)

            harmonyMain(commonMain) {
                lib(projects.ylcsModule.platform.native.harmony.arkts)
            }

            nativeDesktopMain(commonMain)

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)
        }
    }
}
