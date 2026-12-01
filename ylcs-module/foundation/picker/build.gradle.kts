import love.yinlin.gradle.ExportLib
import love.yinlin.gradle.task.BuildDesktopNativeTask
import love.yinlin.repository.PreparePickerSdlTask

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

val sdl = tasks.register<PreparePickerSdlTask>("preparePickerSdl") {
    nativeDirectory.set(rootProject.layout.projectDirectory.dir("native-compose"))
}
tasks.withType<BuildDesktopNativeTask>().configureEach {
    dependsOn(sdl)
    additionalSourceDirs.from(sdl.flatMap { it.sourceDirectory })
}

rachel {
    multiplatform {
        nativeDesktopTarget = true

        interop {
            native {
                cpp("sdl3") {
                    dependencyFiles = files()
                    includeDirs(nativeBridge.sdlSourceDirectory.get().dir("include").asFile.path)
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

            iosMainList(iosMain)

            desktopMain(commonMain) {
                lib(projects.ylcsModule.foundation.libloader)
            }

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            nativeMain(commonMain) {
                lib(libs.skiko)
            }

            windowsMain(nativeMain)

            linuxMain(nativeMain)

            macosMain(nativeMain)
        }
    }
}
