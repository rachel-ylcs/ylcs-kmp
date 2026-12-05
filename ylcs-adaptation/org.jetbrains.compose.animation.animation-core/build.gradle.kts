import org.gradle.kotlin.dsl.withGroovyBuilder

extensions.getByName("adaptation").withGroovyBuilder {
    "upstream"("org.jetbrains.compose.animation:animation-core")
    "native"()
    "harmony"()
}
