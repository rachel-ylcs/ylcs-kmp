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
                    projects.ylcsModule.foundation.compression,
                    projects.ylcsModule.foundation.checksum,
                    ExportLib,
                    projects.ylcsModule.core,
                    projects.ylcsModule.foundation.filesystem,
                )
            }

            commonTest {
                lib(
                    libs.test,
                )
            }
        }
    }
}
