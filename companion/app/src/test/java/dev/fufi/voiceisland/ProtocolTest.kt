package dev.fufi.voiceisland

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException

class ProtocolTest {
    @Test fun hmacMatchesPlugin() = assertEquals("35f496ec448d9291bfcdaa36ee0b5edad6916543bd6c7b0d8d2dc5b9ae34b503", Protocol.hmac("abc", "client:1:2"))

    @Test fun handshakeMatchesRfc6455() =
        assertEquals("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=", Protocol.accept("dGhlIHNhbXBsZSBub25jZQ=="))

    @Test fun readsMaskedFrame() {
        val bytes = intArrayOf(0x81, 0x85, 0x37, 0xfa, 0x21, 0x3d, 0x7f, 0x9f, 0x4d, 0x51, 0x58)
            .map { it.toByte() }.toByteArray()
        assertEquals("Hello", String(Protocol.read(DataInputStream(ByteArrayInputStream(bytes))).payload))
    }

    @Test(expected = IOException::class) fun rejectsUnmaskedFrame() {
        Protocol.read(DataInputStream(ByteArrayInputStream(byteArrayOf(0x81.toByte(), 0))))
    }
}
