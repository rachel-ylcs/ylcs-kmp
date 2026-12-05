import org.gradle.kotlin.dsl.withGroovyBuilder

extensions.getByName("adaptation").withGroovyBuilder {
    "upstream"("io.ktor:ktor-network-tls")
    "harmony"()
}
