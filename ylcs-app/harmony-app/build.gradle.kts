import love.yinlin.repository.C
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

        harmonyApplication {
            bundleName = "${C.namespace}.rachel"
            displayName = C.app.displayName
            deviceTypes = listOf("phone", "tablet")
            permissions = listOf("ohos.permission.INTERNET", "ohos.permission.KEEP_BACKGROUND_RUNNING")
            backgroundModes = listOf("audioPlayback")
            pages = listOf("pages/Index", "pages/RachelWindow")
            deepLinks = listOf("rachel://yinlin.love")
        }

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
