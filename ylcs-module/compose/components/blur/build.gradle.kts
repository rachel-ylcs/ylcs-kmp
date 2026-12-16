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
                    libs.jetbrains.annotation,
                    projects.ylcsModule.compose.shader,
                    ExportLib,
                    projects.ylcsModule.compose.core
                )
            }

            skikoMain(commonMain)

            iosMain(skikoMain)

            harmonyMain(skikoMain)

            desktopMain(skikoMain)

            nativeDesktopMain(skikoMain)

            webMain(skikoMain)

            jsMain(webMain)

            wasmJsMain(webMain)
        }
    }
}
