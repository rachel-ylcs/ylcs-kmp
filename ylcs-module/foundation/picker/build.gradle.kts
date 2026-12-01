import love.yinlin.gradle.ExportLib
import love.yinlin.gradle.task.BuildDesktopNativeTask
import love.yinlin.repository.PreparePickerSdlTask
import love.yinlin.repository.localProperties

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

if (!localProperties.nativeCompose) {
    val sharedSources = rootProject.layout.projectDirectory.dir("native-compose")
    val sdl = tasks.register<PreparePickerSdlTask>("preparePickerSdl") {
        nativeDirectory.set(sharedSources)
    }
    tasks.withType<BuildDesktopNativeTask>().configureEach {
        dependsOn(sdl)
        additionalSourceDirs.from(sdl.flatMap { it.sourceDirectory })
    }
}

rachel {
    multiplatform {
        nativeDesktopTarget = true

        if (nativeDesktopTargetsEnabled) {
            interop {
                val sdlSource = nativeBridge.sdlSourceDirectory.get()

                desktop {
                    cpp(sdlSource.asFile.path)
                }

                native {
                    cpp("sdl3") {
                        dependencyFiles = files()
                        includeDirs(sdlSource.dir("include").asFile.path)
                    }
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

            if (nativeDesktopTargetsEnabled) {
                nativeMain(commonMain) {
                    lib(libs.skiko)
                }

                windowsMain(nativeMain)

                linuxMain(nativeMain)

                macosMain(nativeMain)
            }
        }
    }
}
