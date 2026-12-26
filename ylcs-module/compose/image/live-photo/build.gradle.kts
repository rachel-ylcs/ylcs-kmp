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
                    projects.ylcsModule.core,
                    projects.ylcsModule.compose.image.standard,
                    projects.ylcsModule.foundation.archive,
                    ExportLib,
                    projects.ylcsModule.compose.image.core,
                    projects.ylcsModule.foundation.filesystem,
                )
            }

            androidMain(commonMain)
            skikoMain(commonMain) { lib(libs.skiko) }
            iosMain(skikoMain)
            webMain(skikoMain)
            jsMain(webMain)
            wasmJsMain(webMain)
            val videoMain by create(skikoMain) { lib(projects.ylcsModule.compose.components.media) }
            val pcMain by create(videoMain)
            desktopMain(pcMain)
            nativeDesktopMain(pcMain)
            harmonyMain(videoMain)

            commonTest {
                lib(libs.test)
            }
        }
    }
}
