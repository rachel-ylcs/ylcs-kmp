import org.jetbrains.kotlin.gradle.plugin.mpp.SharedLibrary

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
        libs.plugins.composeMultiplatform,
        libs.plugins.composeCompiler,
    )
}

rachel {
    multiplatform {
        iosTarget = false
        desktopTarget = false
        webTarget = false
        harmonyTarget = true

        harmony {
            binaries.withType(SharedLibrary::class.java).configureEach {
                linkerOpts("-Wl,--pack-dyn-relocs=relr")
            }
        }

        sources {
            harmonyMain {
                lib(
                    projects.ylcsModule.compose.app,
                    projects.ylcsModule.compose.components.qrcode,
                    projects.ylcsModule.compose.components.webview,
                    projects.ylcsApp.app.portal,
                )
            }
        }
    }
}
