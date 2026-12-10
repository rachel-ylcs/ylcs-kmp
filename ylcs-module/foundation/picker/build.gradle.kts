import love.yinlin.gradle.ExportLib
import love.yinlin.gradle.upstreamSource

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

        val sdl by lazy { upstreamSource("sdl") }
        interop {
            desktop {
                cpp(sdl)
            }
            native {
                sources { sdl }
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

            harmonyMain {
                lib(projects.ylcsModule.platform.native.harmony.arkts)
            }

            desktopMain(commonMain) {
                lib(projects.ylcsModule.foundation.libloader)
            }

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            nativeDesktopMain(commonMain)
        }
    }
}
