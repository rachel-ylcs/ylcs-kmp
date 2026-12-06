import love.yinlin.adaptation.localAdaptation
import love.yinlin.repository.C
import org.jetbrains.dokka.gradle.DokkaPlugin

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.dokka,
        libs.plugins.nativeBridge,
    )
}

parent!!.subprojects.forEach { p ->
    if (p != project) {
        p.plugins.withType<DokkaPlugin> {
            dependencies.dokka(dependencies.project(mapOf("path" to p.path)))
        }
    }
}

if (providers.gradleProperty("rachel.dokka").orNull == "true") {
    dependencies {
        for (port in nativeBridge.redirects) {
            val local = gradle.localAdaptation(port.upstream.get(), port.targets.get())?.projectPath
            if (local == null) port.module.orNull?.let { dokka(it) }
            else dokka(project(mapOf("path" to local)))
        }
    }
}

dokka {
    dokkaPublications.html {
        moduleName = "Rachel"
        moduleVersion = C.versionName
        outputDirectory = C.root.docs.dokka
        failOnWarning = false
    }
}
