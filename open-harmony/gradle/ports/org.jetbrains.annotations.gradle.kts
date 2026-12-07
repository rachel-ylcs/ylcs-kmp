import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

val annotations = libs.jetbrains.annotation.get().versionConstraint.requiredVersion
val upstreamSources = configurations.detachedConfiguration(
    dependencies.create("org.jetbrains:annotations-linuxX64:$annotations:sources@jar")
).apply {
    isTransitive = false
}

val prepareAnnotationSources = tasks.register<Sync>("prepareAnnotationSources") {
    from(upstreamSources.elements.map { archives -> archives.map { zipTree(it.asFile) } }) {
        include("commonMain/**", "nonJvmMain/**")
    }
    into(layout.projectDirectory.dir("upstream"))
}
tasks.maybeCreate("prepareKotlinIdeaImport").dependsOn(prepareAnnotationSources)

version = annotations
extensions.configure<KotlinMultiplatformExtension> {
    compilerOptions.optIn.add("kotlin.ExperimentalMultiplatform")
    sourceSets.getByName("commonMain").kotlin.srcDir(prepareAnnotationSources.map { it.destinationDir.resolve("commonMain") })
    sourceSets.getByName("harmonyMain").kotlin.srcDir(prepareAnnotationSources.map { it.destinationDir.resolve("nonJvmMain") })
}
