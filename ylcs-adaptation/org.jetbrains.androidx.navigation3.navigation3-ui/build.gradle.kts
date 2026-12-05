import org.gradle.kotlin.dsl.withGroovyBuilder

extensions.getByName("adaptation").withGroovyBuilder {
    "upstream"("org.jetbrains.androidx.navigation3:navigation3-ui")
    "native"()
    "harmony"()
}
