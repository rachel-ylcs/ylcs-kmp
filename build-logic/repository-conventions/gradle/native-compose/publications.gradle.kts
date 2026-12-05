import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.GenerateMavenPom
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory
import java.util.Properties

val repositoryDirectory = rootDir.parentFile
val inputRepositories = providers.gradleProperty("adaptation.publishing.repositories").orNull.orEmpty().split(',')
    .filter(String::isNotBlank).map { repositoryDirectory.resolve(it).canonicalFile }

fun Element.appendTextElement(name: String, value: String): Element = ownerDocument.createElement(name).also {
    it.textContent = value
    appendChild(it)
}

val stagedPlatforms = mutableSetOf<String>()
for (inputRepository in inputRepositories) {
    require(inputRepository.isDirectory) { "Missing assembled KAR Maven repository: $inputRepository" }
    val identity = Properties().apply { inputRepository.resolve("adaptation-release.properties").inputStream().use(::load) }
    val platform = identity.getProperty("platform")
    require(platform in setOf("native", "harmony") && stagedPlatforms.add(platform)) { "Unexpected or repeated port repository: $platform" }
    val portVersion = gradle.extensions.extraProperties.get("rachel.adaptation.$platform.version") as String
    require(identity.getProperty("version") == portVersion && identity.getProperty("sha256") == gradle.extensions.extraProperties.get("rachel.adaptation.$platform.sha256")) {
        "The assembled $platform artifacts do not match the version catalog"
    }
    val verified = Properties().apply { inputRepository.resolve("verified-kar.properties").inputStream().use(::load) }
    val expectedTargets = if (platform == "native") setOf("mingw_x64", "linux_x64", "macos_arm64") else setOf("ohos_arm64")
    require(verified.getProperty("targets").split(',').toSet() == expectedTargets) { "Incomplete targets for $platform" }
    val archives = inputRepository.walkTopDown().filter { it.isFile && it.name.endsWith(".kar.xz") }.sortedBy { it.path }.toList()
    require(archives.isNotEmpty()) { "Missing Kotlin archives: $inputRepository" }
    val factory = DocumentBuilderFactory.newInstance().apply {
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        setFeature("http://xml.org/sax/features/external-general-entities", false)
        setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        isXIncludeAware = false
    }
    for ((index, archive) in archives.withIndex()) {
        val directory = archive.parentFile
        val artifact = directory.parentFile.name
        val groupName = directory.parentFile.parentFile.relativeTo(inputRepository).invariantSeparatorsPath.replace('/', '.')
        require(groupName.startsWith("love.yinlin.adaptation.$platform.") && directory.name == portVersion) { "Unexpected staging coordinate: $directory" }
        val prefix = "$artifact-$portVersion"
        val pomFile = directory.resolve("$prefix.pom")
        require(pomFile.isFile) { "Missing Native publication: $pomFile" }
        val original = factory.newDocumentBuilder().parse(pomFile).documentElement
        for ((field, expected) in mapOf("groupId" to groupName, "artifactId" to artifact, "version" to portVersion)) {
            val actual = (0 ..< original.childNodes.length).map { original.childNodes.item(it) }.single { it.nodeName == field }.textContent.trim()
            require(actual == expected) { "Wrong $field in $pomFile: $actual" }
        }
        val metadata = directory.resolve("$prefix.module")
        require(metadata.isFile) { "Missing Native Gradle metadata: $metadata" }
        val files = directory.listFiles().orEmpty().filter {
            it.isFile && it.name.startsWith(prefix) && (it == archive || it.extension in setOf("jar", "module", "json", "dat", "txt"))
        }
        require(files.any { it.name == "$prefix-sources.jar" }) { "Missing Native sources: $directory" }
        val publicationName = "$platform$index"

        // Each publication needs a distinct Javadoc archive so its signature task
        // cannot overlap another publication's .jar.asc output.
        val emptyJavadoc = if (files.none { it.name == "${prefix}-javadoc.jar" }) {
            tasks.register<Jar>("${publicationName}EmptyJavadocJar") {
                archiveBaseName.set("${project.name}-${publicationName}")
                archiveClassifier.set("javadoc")
            }
        } else null
        extensions.getByType<PublishingExtension>().publications.create<MavenPublication>(publicationName) {
            groupId = groupName
            artifactId = artifact
            version = portVersion
            for (file in files) artifact(file) {
                extension = if (file == archive) "kar.xz" else file.extension
                classifier = file.name.removePrefix(prefix).removeSuffix(".$extension").removePrefix("-").ifEmpty { null }
            }
            emptyJavadoc?.let { artifact(it) }
            pom.withXml {
                val destination = asElement()
                while (destination.hasChildNodes()) destination.removeChild(destination.firstChild)
                for (index in 0 ..< original.childNodes.length) destination.appendChild(destination.ownerDocument.importNode(original.childNodes.item(index), true))
                if (destination.getElementsByTagName("developers").length == 0) {
                    val developers = destination.ownerDocument.createElement("developers").also { destination.appendChild(it) }
                    val developer = destination.ownerDocument.createElement("developer").also { developers.appendChild(it) }
                    developer.appendTextElement("id", "rachel-ylcs")
                    developer.appendTextElement("name", "Rachel contributors")
                    developer.appendTextElement("url", "https://github.com/rachel-ylcs")
                }
                val scm = (destination.getElementsByTagName("scm").item(0) as? Element)
                    ?: destination.ownerDocument.createElement("scm").also { destination.appendChild(it) }
                while (scm.hasChildNodes()) scm.removeChild(scm.firstChild)
                scm.appendTextElement("url", "https://github.com/rachel-ylcs/ylcs-kmp")
                scm.appendTextElement("connection", "scm:git:https://github.com/rachel-ylcs/ylcs-kmp.git")
                scm.appendTextElement("developerConnection", "scm:git:ssh://git@github.com/rachel-ylcs/ylcs-kmp.git")
            }
        }
        tasks.named<GenerateMavenPom>("generatePomFileFor${publicationName.replaceFirstChar(Char::uppercase)}Publication") {
            inputs.file(pomFile)
        }
    }
}

extensions.configure<PublishingExtension> {
    repositories.maven {
        name = "ReleaseVerification"
        url = uri(layout.buildDirectory.dir("native-publications/repository"))
    }
}

tasks.withType<PublishToMavenRepository>().configureEach {
    doFirst { require(stagedPlatforms.isNotEmpty()) { "Set -Padaptation.publishing.repositories to the verified KAR repositories" } }
}

tasks.named("publishToMavenCentral") {
    doFirst { require(stagedPlatforms == setOf("native", "harmony")) { "Release requires verified Native and OpenHarmony KAR repositories" } }
}
