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

        sources {
            harmonyMain {
                lib(
                    projects.ylcsModule.compose.app,
                    projects.ylcsModule.compose.components.webview,
                    projects.ylcsApp.app.portal,
                )
            }
        }
    }
}
