package dev.fufi.voiceisland

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Schlanker In-Memory-Avatar-Loader für Discord-CDN-Profilbilder (strikt nur HTTPS).
 * Ohne Drittanbieter-Abhängigkeiten, mit LRU-Cache und sauberem Initialen-Fallback.
 */
object AvatarLoader {
    private val cache = LruCache<String, Bitmap>(32)
    private val executor = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val inflight = mutableMapOf<String, MutableList<(Bitmap?) -> Unit>>()

    fun cached(url: String): Bitmap? {
        if (!isAllowedUrl(url)) return null
        return cache.get(url)
    }

    fun load(url: String, onLoaded: (Bitmap?) -> Unit) {
        if (!isAllowedUrl(url)) {
            onLoaded(null)
            return
        }
        cache.get(url)?.let {
            onLoaded(it)
            return
        }
        synchronized(inflight) {
            val waiting = inflight.getOrPut(url) { mutableListOf() }
            waiting.add(onLoaded)
            if (waiting.size > 1) return
        }
        executor.execute {
            val bitmap = runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "VoiceIsland/0.7")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.use { stream ->
                            val raw = BitmapFactory.decodeStream(stream) ?: return@use null
                            Bitmap.createScaledBitmap(raw, 96, 96, true)
                        }
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()

            if (bitmap != null) cache.put(url, bitmap)
            val waiting = synchronized(inflight) { inflight.remove(url) }
            main.post { waiting?.forEach { it(bitmap) } }
        }
    }

    private fun isAllowedUrl(url: String): Boolean =
        url.startsWith("https://cdn.discordapp.com/") || url.startsWith("https://media.discordapp.net/")
}
