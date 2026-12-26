plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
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
                lib(libs.kotlinx.coroutines)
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
            nativeDesktopMain(nativeMain)
            harmonyMain(nativeMain)

            webMain(commonMain)
            jsMain(webMain)
            wasmJsMain(webMain)
        }
    }
}
