package micro.repl.ma7moud3ly.model

/** How an upload to the board ended. */
sealed interface UploadResult {
    /** Size and CRC-32 of the file on the board match what was sent. */
    data object Verified : UploadResult

    /** The board has no `binascii.crc32`, so only the sizes could be compared. */
    data object SizeOnly : UploadResult

    /** Every retry failed; the file on the board was left as it was. */
    data class Failed(val reason: String) : UploadResult
}

/** Something an upload had to send again. */
sealed interface UploadRetry {
    /** Chunk [index] of [total] is sent again, for the [attempt]th time. */
    data class Chunk(val index: Int, val total: Int, val attempt: Int) : UploadRetry

    /** The whole file is sent again, for the [attempt]th time, because of [reason]. */
    data class File(val attempt: Int, val reason: String) : UploadRetry
}

/**
 * A file on the board, as the board reports it.
 *
 * @param size Bytes, from the filesystem.
 * @param crc CRC-32 the board worked out from the content, or null on a board
 * without `binascii.crc32`.
 * @param modified Time of the last change, `yyyy-mm-dd hh:mm:ss` by the board's clock.
 */
data class RemoteFileInfo(
    val size: Long,
    val crc: Long?,
    val modified: String
) {
    /** The CRC as 8 hex digits, the way most tools show it. */
    val crcHex: String? get() = crc?.toString(16)?.padStart(8, '0')?.uppercase()
}
