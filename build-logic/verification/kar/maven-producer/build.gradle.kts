import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPublicationFormat
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import java.util.Properties

plugins {
    `maven-publish`
}

val kar = gradle.extensions.extraProperties
val published = (kar.get("kar.publication") as String).split(':')
group = published[0]
version = published[2]

val unportedSources = tasks.register<Jar>("unportedSources") {
    archiveClassifier.set("sources")
    from(rootDir.resolve("upstream-probe")) { include("commonMain/**") }
}

extensions.configure<KotlinMultiplatformExtension> {
    publishing.publicationFormat.set(KotlinPublicationFormat.KOTLIN_ARCHIVE)
    sourceSets.configureEach {
        kotlin.srcDir(rootDir.resolve("maven-producer/src/$name/kotlin"))
    }
    if (kar.get("kar.platform") == "harmony") {
        val target = targets.getByName("ohosArm64") as KotlinNativeTarget
        target.compilations.getByName("main").cinterops.create("probePosix") {
            definitionFile.set(rootProject.layout.projectDirectory.file("maven-producer/src/harmonyMain/cinterop/probePosix.def"))
        }
    }
    else {
        val compilerProfile = Properties().apply {
            rootDir.resolve("../../../gradle.properties").inputStream().use { load(it) }
        }
        compilerOptions.freeCompilerArgs.addAll(compilerProfile.getProperty("rachel.kotlin.compilerArgs").split(','))
    }
}

publishing {
    publications.withType<MavenPublication>().configureEach {
        if (name == "kotlinMultiplatform") artifactId = published[1]
    }
    repositories.maven {
        name = "KarProbe"
        url = uri(kar.get("kar.repository") as File)
    }
    publications.create<MavenPublication>("unported") {
        groupId = "org.example.karprobe"
        artifactId = "local-probe"
        version = "1.0"
        artifact(unportedSources)
    }
    repositories.maven {
        name = "KarUnported"
        url = uri(kar.get("kar.unportedRepository") as File)
    }
}

tasks.register<WriteProperties>("stageKarProbe") {
    dependsOn("publishKotlinMultiplatformPublicationToKarProbeRepository")
    dependsOn("publishUnportedPublicationToKarUnportedRepository")
    destinationFile.fileValue((kar.get("kar.repository") as File).resolve("adaptation-release.properties"))
    val platform = kar.get("kar.platform") as String
    property("platform", platform)
    property("version", published[2])
    property("sha256", gradle.extensions.extraProperties.get("rachel.adaptation.$platform.sha256") as String)
    property("modules", "${published[0]}:${published[1]}")
}
