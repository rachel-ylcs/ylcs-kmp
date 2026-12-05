package love.yinlin.verification.kar

fun main() {
    check(localProbeValue() == 1) { "The local project probe did not return its platform value" }
    val value = probeValue()
    check(value == 42) { "Expected the desktop probe value 42, got $value" }
    println("KAR native executable: probeValue=$value")
}
