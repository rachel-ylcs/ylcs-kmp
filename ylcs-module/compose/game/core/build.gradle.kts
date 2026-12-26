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
                    libs.compose.resources,
                    projects.ylcsModule.compose.core,
                    projects.ylcsModule.foundation.structure.dependencyGraph,
                )
            }

            skikoMain(commonMain)

            iosMain(skikoMain)

            harmonyMain(skikoMain)

            desktopMain(skikoMain)

            windowsMain(skikoMain)

            linuxMain(skikoMain)

            macosMain(skikoMain)

            jsMain(skikoMain)

            wasmJsMain(skikoMain)
        }
    }
}
