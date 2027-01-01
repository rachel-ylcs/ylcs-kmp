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
                    projects.ylcsModule.platform.libloader,
                    libs.compose.resources,
                    ExportLib,
                    projects.ylcsModule.foundation.startup,
                    projects.ylcsModule.foundation.filesystem,
                    projects.ylcsModule.compose.ui,
                )
            }

            androidMain {
                lib(
                    ExportLib,
                    libs.androidx.activity.compose
                )
            }

            harmonyMain {
                lib(projects.ylcsModule.platform.native.harmony.arkts)
            }
        }
    }
}
