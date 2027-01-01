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

            androidMain {
                lib(
                    ExportLib,
                    libs.androidx.activity,
                )
            }

            harmonyMain {
                lib(
                    ExportLib,
                    projects.ylcsModule.platform.native.harmony.napi,
                )
            }
        }
    }
}
