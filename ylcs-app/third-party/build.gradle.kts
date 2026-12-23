import love.yinlin.gradle.ExportLib

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
        libs.plugins.composeMultiplatform,
        libs.plugins.composeCompiler,
        libs.plugins.androidLibrary,
    )
}

rachel {
    multiplatform {
        nativeDesktopTarget = true
        harmonyTarget = true

        sources {
            commonMain {
                lib(
                    projects.ylcsModule.foundation.cryptography,
                    projects.ylcsModule.foundation.digest,
                    projects.ylcsModule.foundation.parser.lrc,
                    projects.ylcsModule.foundation.network,

                    libs.compose.runtime,
                    libs.compose.resources,

                    ExportLib,
                    projects.ylcsApp.mod,
                )
            }

            desktopTest {
                lib(
                    libs.test,
                    libs.kotlinx.coroutines.test,
                )
            }
        }
    }
}
