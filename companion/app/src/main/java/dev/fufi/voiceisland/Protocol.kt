package dev.fufi.voiceisland

import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Reines Kotlin (ohne Android), damit es als Unit-Test läuft. */
object Protocol {
    fun hmac(key: String, message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
        return mac.doFinal(message.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun accept(key: String): String = java.util.Base64.getEncoder().encodeToString(
        MessageDigest.getInstance("SHA-1")
            .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())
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
        if (length < 0 || length > 16384) throw IOException("frame too large")
        val mask = ByteArray(4).also { input.readFully(it) }
        val data = ByteArray(length.toInt()).also { input.readFully(it) }
        for (i in data.indices) data[i] = (data[i].toInt() xor mask[i % 4].toInt()).toByte()
        return Frame(first and 0x0f, data)
    }

    fun write(out: OutputStream, opcode: Int, data: ByteArray) {
        require(data.size <= 65535)
        out.write(0x80 or opcode)
        if (data.size < 126) out.write(data.size)
        else { out.write(126); out.write(data.size shr 8); out.write(data.size and 0xff) }
        out.write(data)
        out.flush()
    }
}
