package love.yinlin.benchmark.core

import kotlinx.benchmark.*
import love.yinlin.time.StandardFormatter
import love.yinlin.time.toLocalDateTime
import love.yinlin.time.toLong

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class DateBenchmark {
    private companion object {
        const val DATE_TIME_SOURCE = "2026-12-13 21:14:57"
        const val DATE_SOURCE = "2026-12-13"
        const val TIME_SOURCE = "21:14:57"
    }

    private val dateTime = StandardFormatter.DateTime.parse(DATE_TIME_SOURCE)!!
    private val date = StandardFormatter.Date.parse(DATE_SOURCE)!!
    private val time = StandardFormatter.Time.parse(TIME_SOURCE)!!
    private val epochMillis = dateTime.toLong

    @Benchmark
    open fun formatDateTime(): Int = StandardFormatter.DateTime.format(dateTime)!!.length

    @Benchmark
    open fun parseDateTime(): Int = StandardFormatter.DateTime.parse(DATE_TIME_SOURCE)!!.hour

    @Benchmark
    open fun formatDate(): Int = StandardFormatter.Date.format(date)!!.length

    @Benchmark
    open fun parseDate(): Int = StandardFormatter.Date.parse(DATE_SOURCE)!!.day

    @Benchmark
    open fun formatTime(): Int = StandardFormatter.Time.format(time)!!.length

    @Benchmark
    open fun epochToLocalDateTime(): Int = epochMillis.toLocalDateTime!!.hour

    @Benchmark
    open fun localDateTimeToEpoch(): Long = dateTime.toLong
}
