package love.yinlin.foundation.fs

/** A synchronous file handle with no exposed cursor. The caller closes it when finished. */
interface PositionalFileReader : AutoCloseable {
    /**
     * Reads at [position] into [destination] between [start] (inclusive) and [end] (exclusive).
     * Returns zero for an empty range and -1 at EOF. A nonempty read can return fewer bytes than requested.
     * Calls on the same handle must be serialized.
     */
    fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int
}
