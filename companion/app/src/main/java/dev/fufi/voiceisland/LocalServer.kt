package dev.fufi.voiceisland

import org.json.JSONObject
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/** WebSocket-Server nur auf 127.0.0.1. Beide Seiten beweisen den Kopplungscode per HMAC. */
class LocalServer(private val token: String, private val onState: (JSONObject?) -> Unit) {
    private val server = ServerSocket(47615, 4, InetAddress.getByName("127.0.0.1"))
    private val writer = Executors.newSingleThreadExecutor()
    @Volatile private var client: Socket? = null

    fun start() = thread(name = "voice-island-accept") {
        while (!server.isClosed) {
            val socket = try { server.accept() } catch (e: Exception) { break }
            thread(name = "voice-island-client") { serve(socket) }
        }
    }

    private fun serve(socket: Socket) {
        try {
            socket.soTimeout = 5000
            val input = DataInputStream(socket.getInputStream().buffered())
            var key: String? = null
            var size = 0
            while (true) {
                @Suppress("DEPRECATION") val line = input.readLine() ?: return
                size += line.length
                if (size > 8192) return
                if (line.isEmpty()) break
                if (line.startsWith("Sec-WebSocket-Key:", true)) key = line.substringAfter(':').trim()
            }
            val out = socket.getOutputStream()
            out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Accept: ${Protocol.accept(key ?: return)}\r\n\r\n").toByteArray())
            val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            send(socket, JSONObject().put("t", "challenge").put("n", nonce))
            val auth = JSONObject(String(Protocol.read(input).payload))
            val theirs = auth.getString("n")
            if (auth.getString("mac") != Protocol.hmac(token, "client:$nonce:$theirs")) return
            synchronized(this) { client?.close(); client = socket }
            send(socket, JSONObject().put("t", "ok").put("mac", Protocol.hmac(token, "server:$theirs:$nonce")))
            socket.soTimeout = 0
            while (true) {
                val frame = Protocol.read(input)
                if (frame.opcode == 8) break
                if (frame.opcode == 9) synchronized(out) { Protocol.write(out, 10, frame.payload) }
                if (frame.opcode == 1) {
                    val message = JSONObject(String(frame.payload))
                    synchronized(this) { if (client === socket && message.optString("t") == "state") onState(message) }
                }
            }
        } catch (e: Exception) {
            // Verbindung beendet oder ungültige Daten
        } finally {
            socket.close()
            synchronized(this) { if (client === socket) { client = null; onState(null) } }
        }
    }

    private fun send(socket: Socket, message: JSONObject) {
        val out = socket.getOutputStream()
        synchronized(out) { Protocol.write(out, 1, message.toString().toByteArray()) }
    }

    fun command(action: String, value: Boolean, channelId: String) {
        writer.execute {
            val socket = client ?: return@execute
            try {
                send(socket, JSONObject().put("t", "cmd").put("action", action)
                    .put("value", value).put("channelId", channelId))
            } catch (e: Exception) { socket.close() }
        }
    }

    fun stop() {
        server.close()
        client?.close()
        writer.shutdown()
    }
}
