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
        webNodeJs = true

        sources {
            commonMain {
                lib(
                    libs.jetbrains.annotation,
                    ExportLib,
                    projects.ylcsModule.core,
                )
            }

            commonTest {
                lib(
                    libs.test,
                    libs.kotlinx.coroutines.test
                )
            }

            jvmMain {
                lib(libs.mariadb.jdbc)
            }

            nativeMain(cppMain)
        }
    }
}
