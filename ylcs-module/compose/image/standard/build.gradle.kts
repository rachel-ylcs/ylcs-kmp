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
                    projects.ylcsModule.compose.image.svg,
                    ExportLib,
                    projects.ylcsModule.compose.image.core,
                    projects.ylcsModule.foundation.filesystem,
                )
            }

            commonTest {
                lib(libs.test, libs.kotlinx.coroutines.test)
            }
        }
    }
}
