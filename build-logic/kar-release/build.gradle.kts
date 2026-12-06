plugins { id("org.jetbrains.kotlin.jvm") }

dependencies {
    implementation(localGroovy())
    implementation(libs.gradle.xz)
}

kotlin { jvmToolchain(25) }

tasks.register<JavaExec>("mergeKarRepository") {
    group = "publishing"
    description = "Assemble a complete Maven repository from KGP-generated host KARs"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("love.yinlin.repository.publication.KarRepository")
    val fragments = providers.gradleProperty("adaptation.kar.fragments")
    val targets = providers.gradleProperty("adaptation.kar.targets")
    val output = providers.gradleProperty("adaptation.kar.destination")
    doFirst {
        args(rootProject.file(output.get()).absolutePath, targets.get())
        args(fragments.get().split(',').map { rootProject.file(it).absolutePath })
    }
}

tasks.register<JavaExec>("mergeFrameworkKar") {
    group = "publishing"
    description = "Attach the OpenHarmony target to a complete framework Kotlin archive"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("love.yinlin.repository.publication.KarRepository")
    val inputs = listOf("adaptation.framework.base", "adaptation.framework.harmony", "adaptation.framework.output").map(providers::gradleProperty)
    doFirst {
        args("--framework")
        args(inputs.map { rootProject.file(it.get()).absolutePath })
    }
}

tasks.register<JavaExec>("mergeFrameworkKarRepository") {
    group = "publishing"
    description = "Attach OpenHarmony variants to the published framework archive set"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("love.yinlin.repository.publication.KarRepository")
    val inputs = listOf("adaptation.framework.base", "adaptation.framework.harmony", "adaptation.framework.output").map(providers::gradleProperty)
    doFirst {
        args("--framework-repositories")
        args(inputs.map { rootProject.file(it.get()).absolutePath })
    }
}
