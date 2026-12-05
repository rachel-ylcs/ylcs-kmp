import org.gradle.kotlin.dsl.withGroovyBuilder

extensions.getByName("adaptation").withGroovyBuilder {
    "upstream"("org.jetbrains.compose.material3.adaptive:adaptive-navigation3")
    "native"()
    "harmony"()
}
