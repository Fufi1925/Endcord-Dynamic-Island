package dev.fufi.voiceisland

import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Reines Kotlin (ohne Android-Abhängigkeiten), vollständig als JVM-Unit-Test prüfbar. */
object Protocol {
    const val DEFAULT_PORT = 47615
    const val MAX_FRAME_BYTES = 16384
    const val MAX_HEADER_BYTES = 8192

    fun hmac(key: String, message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    /** Constant-time Vergleich zweier hexadezimaler HMAC-Strings. */
    fun hmacEquals(expectedHex: String, actualHex: String): Boolean {
        val a = expectedHex.lowercase().toByteArray(Charsets.UTF_8)
        val b = actualHex.lowercase().toByteArray(Charsets.UTF_8)
        return a.isNotEmpty() && MessageDigest.isEqual(a, b)
    }

    fun normalizeToken(token: String?): String = token?.trim()?.lowercase().orEmpty()

    fun isValidToken(token: String?): Boolean {
        val normalized = normalizeToken(token)
        return normalized.isNotEmpty() && normalized.length <= 256
    }

    fun accept(key: String): String = java.util.Base64.getEncoder().encodeToString(
        MessageDigest.getInstance("SHA-1")
            .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.UTF_8))
    )

    data class Frame(val opcode: Int, val payload: ByteArray)

    fun read(input: DataInputStream): Frame {
        val first = input.readUnsignedByte()
        val second = input.readUnsignedByte()
        if (first and 0x80 == 0 || first and 0x70 != 0) throw IOException("fragmented or extended frame")
        if (second and 0x80 == 0) throw IOException("unmasked client frame")
        var length = (second and 0x7f).toLong()
        if (length == 126L) length = input.readUnsignedShort().toLong()
        else if (length == 127L) length = input.readLong()
        if (length < 0 || length > MAX_FRAME_BYTES) throw IOException("frame too large")
        val mask = ByteArray(4).also { input.readFully(it) }
        val data = ByteArray(length.toInt()).also { input.readFully(it) }
        for (i in data.indices) data[i] = (data[i].toInt() xor mask[i % 4].toInt()).toByte()
        return Frame(first and 0x0f, data)
    }

    fun write(out: OutputStream, opcode: Int, data: ByteArray) {
        require(data.size <= 65535) { "outgoing frame too large" }
        require(opcode in 0..15) { "invalid opcode" }
        out.write(0x80 or opcode)
        if (data.size < 126) {
            out.write(data.size)
        } else {
            out.write(126)
            out.write((data.size shr 8) and 0xff)
            out.write(data.size and 0xff)
        }
        out.write(data)
        out.flush()
    }

    fun writeClose(out: OutputStream, code: Int = 1000) {
        val payload = byteArrayOf(((code shr 8) and 0xff).toByte(), (code and 0xff).toByte())
        write(out, 8, payload)
    }
}
