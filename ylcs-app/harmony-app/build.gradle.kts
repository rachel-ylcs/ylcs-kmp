plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.kotlinMultiplatform,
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
                    projects.ylcsModule.core,
                    libs.compose.foundation,
                    libs.compose.foundation.layout,
                    libs.compose.runtime,
                    libs.compose.ui,
                    libs.compose.ui.graphics,
                    libs.compose.ui.text,
                    libs.compose.ui.unit,
                    libs.compose.ui.geometry,
                    libs.skiko,
                )
            }
        }
    }
}
