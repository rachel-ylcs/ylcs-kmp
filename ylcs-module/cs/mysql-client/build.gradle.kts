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

        interop {
            ios {
                sources("src/nativeMain/cpp")
            }
            harmony {
                sources("src/nativeMain/cpp")
            }
        }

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

            jvmMain(commonMain) {
                lib(libs.mariadb.jdbc)
            }

            androidMain(jvmMain)

            desktopMain(jvmMain)

            nativeMain(commonMain)

            iosMain(nativeMain)

            harmonyMain(nativeMain)

            webMain(commonMain)

            jsMain(webMain)

            wasmJsMain(webMain)

            windowsMain(nativeMain)

            linuxMain(nativeMain)

            macosMain(nativeMain)
        }
    }
}
