package love.yinlin.verification.kar

expect fun localPlatformValue(): Int

fun localProbeValue(): Int = localPlatformValue()
