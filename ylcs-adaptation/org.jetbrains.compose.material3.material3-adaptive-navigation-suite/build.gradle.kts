import org.gradle.kotlin.dsl.withGroovyBuilder

extensions.getByName("adaptation").withGroovyBuilder {
    "upstream"("org.jetbrains.compose.material3:material3-adaptive-navigation-suite")
    "native"()
    "harmony"()
}
