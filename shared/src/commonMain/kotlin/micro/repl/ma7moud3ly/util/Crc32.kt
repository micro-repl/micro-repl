package micro.repl.ma7moud3ly.util

/**
 * CRC-32 (IEEE 802.3, the one in zlib and MicroPython's `binascii.crc32`).
 *
 * Common code has no `java.util.zip`, so this is the small table-driven version.
 * Values are unsigned and returned as [Long], the way the board prints them.
 */
object Crc32 {

    private val table = IntArray(256) { n ->
        var c = n
        repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
        c
    }

    /**
     * The CRC of [bytes] from [from] until [to], continuing from [crc], the CRC of
     * whatever came before them (0 for a start).
     */
    fun of(bytes: ByteArray, from: Int = 0, to: Int = bytes.size, crc: Long = 0L): Long {
        var c = crc.toInt().inv()
        for (i in from until to) {
            c = table[(c xor bytes[i].toInt()) and 0xFF] xor (c ushr 8)
        }
        return c.inv().toLong() and 0xFFFFFFFFL
    }
}
