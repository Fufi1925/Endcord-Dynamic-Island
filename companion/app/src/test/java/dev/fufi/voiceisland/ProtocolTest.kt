package dev.fufi.voiceisland

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException

class ProtocolTest {
    @Test
    fun hmacMatchesPlugin() = assertEquals(
        "35f496ec448d9291bfcdaa36ee0b5edad6916543bd6c7b0d8d2dc5b9ae34b503",
        Protocol.hmac("abc", "client:1:2")
    )

    @Test
    fun hmacHandlesUtf8() {
        val h1 = Protocol.hmac("Schlüssel", "äöü € Voice")
        val h2 = Protocol.hmac("Schlüssel", "äöü € Voice")
        assertTrue(Protocol.hmacEquals(h1, h2))
        assertTrue(Protocol.hmacEquals(h1.uppercase(), h2))
        assertFalse(Protocol.hmacEquals(h1, "0".repeat(h1.length)))
        assertFalse(Protocol.hmacEquals("", ""))
    }

    @Test
    fun tokenValidationWorks() {
        assertTrue(Protocol.isValidToken("abc"))
        assertTrue(Protocol.isValidToken("  ABCDEF  "))
        assertFalse(Protocol.isValidToken(""))
        assertFalse(Protocol.isValidToken("   "))
        assertFalse(Protocol.isValidToken("a".repeat(257)))
        assertEquals("abcdef", Protocol.normalizeToken("  AbCdEf "))
    }

    @Test
    fun handshakeMatchesRfc6455() =
        assertEquals("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=", Protocol.accept("dGhlIHNhbXBsZSBub25jZQ=="))

    @Test
    fun readsMaskedFrame() {
        val bytes = intArrayOf(0x81, 0x85, 0x37, 0xfa, 0x21, 0x3d, 0x7f, 0x9f, 0x4d, 0x51, 0x58)
            .map { it.toByte() }.toByteArray()
        assertEquals("Hello", String(Protocol.read(DataInputStream(ByteArrayInputStream(bytes))).payload))
    }

    @Test
    fun writesShortAndMediumFrames() {
        val shortOut = ByteArrayOutputStream()
        Protocol.write(shortOut, 1, "hi".toByteArray(Charsets.UTF_8))
        assertArrayEquals(byteArrayOf(0x81.toByte(), 2, 'h'.code.toByte(), 'i'.code.toByte()), shortOut.toByteArray())

        val mediumPayload = ByteArray(200) { 'x'.code.toByte() }
        val medOut = ByteArrayOutputStream()
        Protocol.write(medOut, 1, mediumPayload)
        val raw = medOut.toByteArray()
        assertEquals(0x81.toByte(), raw[0])
        assertEquals(126.toByte(), raw[1])
        assertEquals(0.toByte(), raw[2])
        assertEquals(200.toByte(), raw[3])
        assertEquals(204, raw.size)
    }

    @Test
    fun writesCloseFrame() {
        val out = ByteArrayOutputStream()
        Protocol.writeClose(out, 4001)
        assertArrayEquals(byteArrayOf(0x88.toByte(), 2, 0x0f.toByte(), 0xa1.toByte()), out.toByteArray())
    }

    @Test(expected = IOException::class)
    fun rejectsUnmaskedFrame() {
        Protocol.read(DataInputStream(ByteArrayInputStream(byteArrayOf(0x81.toByte(), 0))))
    }

    @Test(expected = IOException::class)
    fun rejectsFragmentedFrame() {
        Protocol.read(DataInputStream(ByteArrayInputStream(byteArrayOf(0x01.toByte(), 0x80.toByte()))))
    }

    @Test(expected = IOException::class)
    fun rejectsExtendedRsvBits() {
        Protocol.read(DataInputStream(ByteArrayInputStream(byteArrayOf(0x91.toByte(), 0x80.toByte()))))
    }

    @Test(expected = IOException::class)
    fun rejectsOversizedFrame() {
        // 126 + length 20000 (> MAX_FRAME_BYTES 16384)
        Protocol.read(
            DataInputStream(
                ByteArrayInputStream(byteArrayOf(0x81.toByte(), 0xfe.toByte(), 0x4e.toByte(), 0x20.toByte()))
            )
        )
    }
}
