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
                    projects.ylcsModule.foundation.filesystem,
                )
            }

            androidMain {
                lib(
                    ExportLib,
                    libs.mmkv
                )
            }

            iosMain {
                lib(
                    ExportLib,
                    libs.mmkv
                )
            }

            desktopMain(cppMain) {
                lib(projects.ylcsModule.platform.libloader)
            }

            cinteropMain(cppMain)

            nativeDesktopMain(cinteropMain)

            harmonyMain(cinteropMain)
        }
    }
}
