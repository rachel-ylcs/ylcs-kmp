import org.gradle.kotlin.dsl.withGroovyBuilder

extensions.getByName("adaptation").withGroovyBuilder {
    "upstream"("org.jetbrains.compose.ui:ui-graphics")
    "native"()
    "harmony"()
}
