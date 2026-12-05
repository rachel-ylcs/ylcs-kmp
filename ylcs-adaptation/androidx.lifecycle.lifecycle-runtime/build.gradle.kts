import org.gradle.kotlin.dsl.withGroovyBuilder

extensions.getByName("adaptation").withGroovyBuilder {
    "upstream"("androidx.lifecycle:lifecycle-runtime")
    "harmony"()
}
