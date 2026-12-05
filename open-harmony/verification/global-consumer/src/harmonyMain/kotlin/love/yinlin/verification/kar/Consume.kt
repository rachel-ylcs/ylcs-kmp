package love.yinlin.verification.kar

import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName

@OptIn(ExperimentalNativeApi::class)
@CName("rachel_kar_probe_value")
fun readProbeValue(): Int {
    check(localProbeValue() == 1) { "The local project probe did not return its platform value" }
    return probeValue()
}
