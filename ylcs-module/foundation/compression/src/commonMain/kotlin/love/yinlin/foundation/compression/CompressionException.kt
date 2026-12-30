package love.yinlin.foundation.compression

sealed class CompressionException private constructor(message: String, val offset: Int = -1) : IllegalArgumentException(if (offset < 0) message else "$message at byte $offset.") {
    class ChecksumMismatch(message: String, offset: Int = -1) : CompressionException(message, offset)

    class InvalidArgument(message: String, offset: Int = -1) : CompressionException(message, offset)

    class InvalidData(message: String, offset: Int = -1) : CompressionException(message, offset)

    class OutputLimitExceeded(message: String, offset: Int = -1) : CompressionException(message, offset)

    class OutputTooSmall(message: String, offset: Int = -1) : CompressionException(message, offset)

    class TruncatedInput(message: String, offset: Int = -1) : CompressionException(message, offset)

    class UnsupportedFormat(message: String, offset: Int = -1) : CompressionException(message, offset)
}
