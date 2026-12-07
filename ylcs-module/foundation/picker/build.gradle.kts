import love.yinlin.gradle.ExportLib
import love.yinlin.gradle.upstreamSource

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.kotlinSerialization,
        libs.plugins.nativeBridge,
        libs.plugins.androidLibrary,
        libs.plugins.mavenPublish,
        libs.plugins.dokka,
    )
}

rachel {
    multiplatform {
        nativeDesktopTarget = true
        harmonyTarget = true

        interop {
            desktop {
                cpp(upstreamSource("sdl"))
            }
            native {
                cpp("sdl3") {
                    dependencyFiles = files()
                    includeDirs(upstreamSource("sdl").dir("include").asFile)
                }
            }
        }

        sources {
            commonMain {
                lib(
                    ExportLib,
                    projects.ylcsModule.foundation.filesystem,
                )
            }

            iosMain(commonMain)

            desktopMain(commonMain) {
                lib(projects.ylcsModule.foundation.libloader)
            }

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            nativeDesktopMain(commonMain) {
                lib(libs.skiko)
            }
        }
    }
}
