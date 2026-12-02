package love.yinlin.harmony.verification

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.io.Buffer
import kotlinx.io.buffered
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteString
import kotlinx.io.write
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.io.decodeFromSource
import kotlinx.serialization.json.io.encodeToSink
import kotlin.time.Instant

@Serializable
private data class ProbeRecord(val name: String, val date: LocalDate)

@OptIn(ExperimentalSerializationApi::class)
internal fun verifyKotlinxLibraries(pid: Int) {
    val record = ProbeRecord("鸿蒙", LocalDate(2026, 12, 1))
    val json = Json.encodeToString(record)
    check(Json.decodeFromString<ProbeRecord>(json) == record) { "JSON round trip failed" }

    val bytes = json.encodeToByteString()
    val buffer = Buffer()
    Json.encodeToSink(record, buffer)
    check(Json.decodeFromSource<ProbeRecord>(buffer) == record) { "JSON IO round trip failed" }
    buffer.write(bytes)
    check(buffer.readByteString() == bytes) { "ByteString round trip failed" }

    val directory = Path(SystemTemporaryDirectory, "rachel-kotlinx-probe-$pid")
    val original = Path(directory, "original")
    val moved = Path(directory, "moved")
    SystemFileSystem.createDirectories(directory, mustCreate = true)
    try {
        SystemFileSystem.sink(original).buffered().use { it.write(bytes) }
        SystemFileSystem.atomicMove(original, moved)
        check(SystemFileSystem.list(directory).single() == moved) { "Directory listing did not include the renamed file" }
        check(SystemFileSystem.metadataOrNull(moved)?.size == bytes.size.toLong()) { "File size did not match the bytes written" }
        check(SystemFileSystem.source(moved).buffered().use { it.readByteString() } == bytes) { "File contents did not match the bytes written" }
        check(!SystemFileSystem.exists(original)) { "Atomic move left the source file in place" }
    }
    finally {
        SystemFileSystem.delete(original, mustExist = false)
        SystemFileSystem.delete(moved, mustExist = false)
        SystemFileSystem.delete(directory, mustExist = true)
    }

    val systemZone = TimeZone.currentSystemDefault()
    check(systemZone.id in TimeZone.availableZoneIds) { "System time zone ${systemZone.id} was absent from tzdata" }
    val newYork = TimeZone.of("America/New_York")
    check(newYork.offsetAt(Instant.parse("2026-01-15T12:00:00Z")).totalSeconds == -5 * 3600) { "Incorrect standard time offset" }
    check(newYork.offsetAt(Instant.parse("2026-07-15T12:00:00Z")).totalSeconds == -4 * 3600) { "Incorrect daylight saving time offset" }
}
