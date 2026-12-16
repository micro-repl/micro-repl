package micro.repl.ma7moud3ly.util

import kotlin.test.Test
import kotlin.test.assertEquals

class Crc32Test {

    @Test
    fun knownValues() {
        assertEquals(0L, Crc32.of(ByteArray(0)))
        // the standard check value
        assertEquals(0xCBF43926L, Crc32.of("123456789".encodeToByteArray()))
        assertEquals(0x2144DF1CL, Crc32.of(byteArrayOf(0, 0, 0, 0)))
    }

    @Test
    fun continuesAcrossPieces() {
        val bytes = ByteArray(5000) { (it * 31 + 7).toByte() }
        val whole = Crc32.of(bytes)
        val first = Crc32.of(bytes, 0, 1234)
        assertEquals(whole, Crc32.of(bytes, 1234, bytes.size, first))
    }
}
