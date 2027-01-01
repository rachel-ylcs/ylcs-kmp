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

        sources {
            commonMain {
                lib(
                    libs.kotlinx.atomicfu,
                    ExportLib,
                    projects.ylcsModule.runtime,
                    libs.androidx.annotation,
                    libs.androidx.collection,

                    libs.kotlinx.coroutines,
                    libs.kotlinx.io,
                    libs.kotlinx.datetime,
                    libs.kotlinx.json,
                )
            }

            commonTest {
                lib(
                    libs.test,
                    libs.kotlinx.coroutines.test
                )
            }

            androidMain {
                lib(
                    ExportLib,
                    libs.kotlinx.coroutines.android,
                )
            }

            // appleMain是原生objc，desktopMain是基于jvm的，不许在这加appleMain了:(
            desktopMain {
                lib(
                    ExportLib,
                    libs.kotlinx.coroutines.swing
                )
            }

            webMain {
                lib(
                    ExportLib,
                    projects.ylcsModule.platform.web.core
                )
            }
        }
    }
}
