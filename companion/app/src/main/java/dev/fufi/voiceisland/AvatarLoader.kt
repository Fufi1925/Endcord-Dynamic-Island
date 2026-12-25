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
    private val inflight = HashSet<String>()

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
            if (!inflight.add(url)) return
        }
        executor.execute {
            val bitmap = runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    instanceFollowRedirects = true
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
            synchronized(inflight) { inflight.remove(url) }
            main.post { onLoaded(bitmap) }
        }
    }

    private fun isAllowedUrl(url: String): Boolean =
        url.startsWith("https://cdn.discordapp.com/") || url.startsWith("https://media.discordapp.net/")
}
