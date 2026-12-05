import org.gradle.kotlin.dsl.withGroovyBuilder

extensions.getByName("adaptation").withGroovyBuilder {
    "upstream"("org.jetbrains.compose.components:components-resources")
    "native"()
    "harmony"()
}
