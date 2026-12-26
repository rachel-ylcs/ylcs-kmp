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
                    ExportLib,
                    projects.ylcsModule.compose.image.core,
                )
            }

            commonTest {
                lib(libs.test, libs.kotlinx.coroutines.test)
            }

            androidMain(commonMain)
            skikoMain(commonMain)
            desktopMain(skikoMain)
            nativeDesktopMain(skikoMain)
            iosMain(skikoMain)
            webMain(skikoMain)
            jsMain(webMain)
            wasmJsMain(webMain)
            harmonyMain(skikoMain)
        }
    }
}
