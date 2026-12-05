import org.jetbrains.dokka.gradle.DokkaExtension
import java.net.URI

apply(plugin = "org.jetbrains.dokka")

val sourceDirectory = layout.projectDirectory.dir("src")
val sourceLinkRoot = sourceDirectory.asFile.relativeTo(rootDir.resolve("../../..").canonicalFile).invariantSeparatorsPath
extensions.configure<DokkaExtension> {
    dokkaSourceSets.configureEach {
        sourceLink {
            localDirectory.set(sourceDirectory)
            remoteUrl.set(URI("https://github.com/rachel-ylcs/ylcs-kmp/tree/main/$sourceLinkRoot"))
            remoteLineSuffix.set("#L")
        }
    }
}

val documentation = layout.buildDirectory.dir("dokka/html")
tasks.register("verifyDokka") {
    group = "verification"
    dependsOn("dokkaGeneratePublicationHtml")
    inputs.dir(documentation)
    doLast {
        val pages = documentation.get().asFile.walkTopDown().filter { it.extension == "html" }
        check(pages.any { html ->
            val contents = html.readText()
            "adaptationProbePlatform" in contents && "ProbeDocumentation.kt#L" in contents
        }) { "Dokka did not document the platform source with a source link: ${documentation.get()}" }
    }
}
