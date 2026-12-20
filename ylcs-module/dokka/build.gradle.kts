import love.yinlin.repository.C
import org.jetbrains.dokka.gradle.DokkaExtension
import org.jetbrains.dokka.gradle.DokkaPlugin
import org.jetbrains.dokka.gradle.engine.plugins.DokkaHtmlPluginParameters

plugins {
    install(
        libs.plugins.rachel,
        libs.plugins.dokka,
    )
}

val siteDocs = providers.gradleProperty("rachel.dokka").orNull == "true"
val siteTemplates = layout.projectDirectory.dir("templates")
fun DokkaExtension.configureSiteHeader() {
    pluginsConfiguration.named("html", DokkaHtmlPluginParameters::class.java) {
        templatesDir.set(siteTemplates)
        homepageLink.set("harmony/index.html")
    }
}

parent!!.subprojects.forEach { p ->
    if (p != project) {
        p.plugins.withType<DokkaPlugin> {
            dependencies.dokka(dependencies.project(mapOf("path" to p.path)))
            if (siteDocs) p.extensions.getByType<DokkaExtension>().configureSiteHeader()
        }
    }
}

dokka {
    if (siteDocs) configureSiteHeader()
    dokkaPublications.html {
        moduleName = "Rachel"
        moduleVersion = C.versionName
        outputDirectory = C.root.docs.dokka
        failOnWarning = false
    }
}
