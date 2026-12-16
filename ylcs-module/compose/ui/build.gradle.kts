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
            commonTest {
                lib(libs.test)
            }

            commonMain {
                lib(
                    libs.androidx.navigation.event,
                    libs.compose.resources,
                    ExportLib,
                    libs.compose.animation,
                    projects.ylcsModule.compose.theme,
                )
            }

            pcMain(commonMain)

            desktopMain(pcMain)

            nativeDesktopMain(pcMain)
        }
    }
}
