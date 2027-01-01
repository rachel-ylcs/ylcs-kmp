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
                    ExportLib,
                    projects.ylcsModule.compose.ui,
                    projects.ylcsModule.compose.platformView,
                )
            }

            commonTest {
                lib(libs.test)
            }

            androidMain {
                lib(
                    libs.scan.android,
                    libs.scan.camera.android
                )
            }

            harmonyMain {
                lib(
                    projects.ylcsModule.foundation.filesystem,
                    projects.ylcsModule.platform.native.harmony.arkts,
                )
            }

            webMain {
                lib(npm(libs.npm.jsqr))
            }
        }
    }
}
