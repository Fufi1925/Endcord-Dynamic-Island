package dev.fufi.voiceisland

import org.json.JSONObject
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Lokaler WebSocket-Server ausschließlich auf 127.0.0.1:47615.
 * Beide Seiten authentifizieren sich gegenseitig per HMAC-SHA256 (Constant-Time-Vergleich).
 */
class LocalServer(
    private val token: String,
    private val onState: (JSONObject?) -> Unit,
    private val onConnection: (connected: Boolean, detail: String) -> Unit
) {
    private val server = ServerSocket(Protocol.DEFAULT_PORT, 4, InetAddress.getByName("127.0.0.1"))
    private val writer = Executors.newSingleThreadExecutor { r ->
        Thread(r, "voice-island-writer").apply { isDaemon = true }
    }
    private val random = SecureRandom()

    private class ClientSession(val socket: Socket, val out: OutputStream) {
        val writeLock = Any()
        fun send(opcode: Int, data: ByteArray) {
            synchronized(writeLock) { Protocol.write(out, opcode, data) }
        }
        fun sendJson(message: JSONObject) {
            send(1, message.toString().toByteArray(Charsets.UTF_8))
        }
        fun closeQuietly() {
            runCatching { socket.close() }
        }
    }

    @Volatile private var activeSession: ClientSession? = null

    fun start() = thread(name = "voice-island-accept", isDaemon = true) {
        onConnection(false, "Wartet auf Endcord-Plugin (127.0.0.1:${Protocol.DEFAULT_PORT})")
        while (!server.isClosed) {
            val socket = try { server.accept() } catch (_: Exception) { break }
            thread(name = "voice-island-client", isDaemon = true) { serve(socket) }
        }
    }

    private fun serve(socket: Socket) {
        var session: ClientSession? = null
        try {
            socket.soTimeout = 5000
            socket.tcpNoDelay = true
            val input = DataInputStream(socket.getInputStream().buffered())
            var wsKey: String? = null
            var upgradeWebSocket = false
            var totalSize = 0
            while (true) {
                @Suppress("DEPRECATION")
                val line = input.readLine() ?: return
                totalSize += line.length
                if (totalSize > Protocol.MAX_HEADER_BYTES) return
                if (line.isEmpty()) break
                if (line.startsWith("Sec-WebSocket-Key:", true)) {
                    wsKey = line.substringAfter(':').trim()
                } else if (line.startsWith("Upgrade:", true) && line.substringAfter(':').trim().equals("websocket", true)) {
                    upgradeWebSocket = true
                }
            }
            if (!upgradeWebSocket || wsKey.isNullOrEmpty()) return

            val out = socket.getOutputStream()
            val response = "HTTP/1.1 101 Switching Protocols\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Accept: ${Protocol.accept(wsKey)}\r\n\r\n"
            out.write(response.toByteArray(Charsets.US_ASCII))
            out.flush()

            val current = ClientSession(socket, out)
            session = current

            val serverNonce = ByteArray(16).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
            current.sendJson(JSONObject().put("t", "challenge").put("n", serverNonce))

            val authFrame = Protocol.read(input)
            if (authFrame.opcode != 1) return
            val auth = JSONObject(String(authFrame.payload, Charsets.UTF_8))
            if (auth.optString("t") != "auth") return
            val clientNonce = auth.optString("n")
            val clientMac = auth.optString("mac")
            if (clientNonce.isEmpty() || !Protocol.isValidToken(token)) return

            val expectedClientMac = Protocol.hmac(Protocol.normalizeToken(token), "client:$serverNonce:$clientNonce")
            if (!Protocol.hmacEquals(expectedClientMac, clientMac)) {
                onConnection(false, "Kopplungscode stimmt nicht überein")
                runCatching { synchronized(current.writeLock) { Protocol.writeClose(current.out, 4001) } }
                return
            }

            synchronized(this) {
                activeSession?.closeQuietly()
                activeSession = current
            }
            val serverMac = Protocol.hmac(Protocol.normalizeToken(token), "server:$clientNonce:$serverNonce")
            current.sendJson(JSONObject().put("t", "ok").put("mac", serverMac))
            onConnection(true, "Verbunden mit Endcord-Plugin")

            socket.soTimeout = 0
            while (true) {
                val frame = Protocol.read(input)
                when (frame.opcode) {
                    8 -> break
                    9 -> current.send(10, frame.payload)
                    1 -> {
                        val message = JSONObject(String(frame.payload, Charsets.UTF_8))
                        if (message.optString("t") == "state") {
                            val isCurrent = synchronized(this) { activeSession === current }
                            if (isCurrent) onState(message)
                        }
                    }
                    else -> { /* ignorieren */ }
                }
            }
        } catch (_: Exception) {
            // Verbindung beendet oder ungültige Daten
        } finally {
            session?.closeQuietly() ?: runCatching { socket.close() }
            val wasActive = synchronized(this) {
                if (session != null && activeSession === session) {
                    activeSession = null
                    true
                } else {
                    false
                }
            }
            if (wasActive) {
                onState(null)
                onConnection(false, "Verbindung getrennt — wartet auf Endcord-Plugin")
            }
        }
    }

    fun command(action: String, value: Boolean, channelId: String) {
        if (channelId.isEmpty()) return
        writer.execute {
            val session = activeSession ?: return@execute
            try {
                session.sendJson(
                    JSONObject()
                        .put("t", "cmd")
                        .put("action", action)
                        .put("value", value)
                        .put("channelId", channelId)
                )
            } catch (_: Exception) {
                session.closeQuietly()
            }
        }
    }

    fun stop() {
        runCatching { server.close() }
        val session = synchronized(this) {
            val s = activeSession
            activeSession = null
            s
        }
        session?.closeQuietly()
        writer.shutdownNow()
    }
}
