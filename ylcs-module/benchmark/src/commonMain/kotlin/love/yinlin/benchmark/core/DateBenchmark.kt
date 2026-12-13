package love.yinlin.benchmark.core

import kotlinx.benchmark.*
import love.yinlin.extension.DateEx
import love.yinlin.extension.toLocalDateTime
import love.yinlin.extension.toLong

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class DateBenchmark {
    private companion object {
        const val DATE_TIME_SOURCE = "2026-12-13 21:14:57"
        const val DATE_SOURCE = "2026-12-13"
        const val TIME_SOURCE = "21:14:57"
    }

    private val dateTime = DateEx.Formatter.standardDateTime.parse(DATE_TIME_SOURCE)!!
    private val date = DateEx.Formatter.standardDate.parse(DATE_SOURCE)!!
    private val time = DateEx.Formatter.standardTime.parse(TIME_SOURCE)!!
    private val epochMillis = dateTime.toLong

    @Benchmark
    open fun formatDateTime(): Int = DateEx.Formatter.standardDateTime.format(dateTime)!!.length

    @Benchmark
    open fun parseDateTime(): Int = DateEx.Formatter.standardDateTime.parse(DATE_TIME_SOURCE)!!.hour

    @Benchmark
    open fun formatDate(): Int = DateEx.Formatter.standardDate.format(date)!!.length

    @Benchmark
    open fun parseDate(): Int = DateEx.Formatter.standardDate.parse(DATE_SOURCE)!!.day

    @Benchmark
    open fun formatTime(): Int = DateEx.Formatter.standardTime.format(time)!!.length

    @Benchmark
    open fun epochToLocalDateTime(): Int = epochMillis.toLocalDateTime!!.hour

    @Benchmark
    open fun localDateTimeToEpoch(): Long = dateTime.toLong
}
