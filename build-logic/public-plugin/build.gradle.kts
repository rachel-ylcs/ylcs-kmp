import org.gradle.api.publish.maven.MavenPublication

plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-gradle-plugin`
    `maven-publish`
}

group = "love.yinlin"
version = libs.versions.rachel.get()

val bootstrap = sourceSets.create("bootstrap")
sourceSets.main {
    compileClasspath += bootstrap.output
    runtimeClasspath += bootstrap.output
}

dependencies {
    compileOnly(localGroovy())
    add(bootstrap.compileOnlyConfigurationName, gradleApi())
    add(bootstrap.compileOnlyConfigurationName, gradleKotlinDsl())
    implementation(libs.gradle.plugin.kotlin)
    compileOnly("org.jetbrains.kotlin:kotlin-gradle-plugin-idea:${libs.versions.kotlin.get()}")
    compileOnly("org.jetbrains.kotlin:kotlin-klib-commonizer-api:${libs.versions.kotlin.get()}")
    implementation(libs.gradle.plugin.android)
    implementation(libs.gradle.plugin.compose)
    implementation(libs.gradle.plugin.composeCompiler)
    implementation(libs.gradle.plugin.serialization)
    implementation(libs.gradle.plugin.mavenPublish)
    implementation(libs.gradle.plugin.dokka)
    compileOnly(project(":native-bridge"))
}

kotlin {
    jvmToolchain(25)
    sourceSets.main { kotlin.srcDirs("src/nativeBinary/kotlin", "src/nativeIde/kotlin", "src/nativeForwardDeclarationsIde/kotlin") }
}

val bootstrapJar = tasks.register<Jar>("bootstrapJar") {
    description = "编译构建启动器"
    archiveClassifier = bootstrap.name
    from(bootstrap.output)
}

configurations.create("bootstrapElements") {
    isCanBeConsumed = true
    isCanBeResolved = false
    outgoing.artifact(bootstrapJar)
}

tasks.jar {
    from(bootstrap.output)
}

tasks.withType<Jar>().matching { it.name == "sourcesJar" }.configureEach { from(bootstrap.allSource) }

afterEvaluate {
    publishing.publications.named<MavenPublication>("pluginMaven") { artifact(bootstrapJar) }
}

gradlePlugin {
    plugins {
        create("rachel") {
            id = libs.plugins.rachel.get().pluginId
            implementationClass = "love.yinlin.gradle.RachelPlugin"
            displayName = "Rachel build templates"
            description = "Kotlin Multiplatform, application and CMake build templates"
        }
    }
}

publishing {
    repositories {
        maven {
            name = "localPluginRepository"
            url = layout.buildDirectory.dir("plugin-repository").get().asFile.toURI()
        }
    }
}
