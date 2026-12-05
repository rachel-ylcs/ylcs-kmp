import org.gradle.kotlin.dsl.withGroovyBuilder

extensions.getByName("adaptation").withGroovyBuilder {
    "upstream"("org.jetbrains.kotlinx:kotlinx-coroutines-test")
    "harmony"()
}
