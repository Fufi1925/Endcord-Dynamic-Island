package dev.fufi.voiceisland

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import kotlin.math.hypot
import kotlin.math.min

/**
 * Optionale lokale 5-Band-FFT-Auswertung über android.media.audiofx.Visualizer(0)
 * (Ausgabe-Mix, z. B. fremde Stimmen im Call).
 *
 * Datenschutz: Es wird NICHTS aufgenommen, gespeichert oder gesendet.
 * Es werden ausschließlich 5 geglättete Frequenz-Pegel (0f..1f) im RAM berechnet.
 */
class AudioLevelMonitor(private val context: Context) {
    private var visualizer: Visualizer? = null

    @Volatile
    var isActive: Boolean = false
        private set

    @Volatile
    var lastLevels: FloatArray = FloatArray(5)
        private set

    @Volatile
    var hasSignal: Boolean = false
        private set

    private val smoothed = FloatArray(5)

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun start(): Boolean {
        if (isActive) return true
        if (!hasPermission()) return false
        return runCatching {
            val v = Visualizer(0).apply {
                val range = Visualizer.getCaptureSizeRange()
                captureSize = min(range[1], 256).coerceAtLeast(range[0])
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft == null || fft.size < 16) return
                            processFft(fft)
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    false,
                    true
                )
                enabled = true
            }
            visualizer = v
            isActive = true
            true
        }.getOrElse {
            stop()
            false
        }
    }

    private fun processFft(fft: ByteArray) {
        // 5 logarithmisch angelehnte Frequenzbänder (Bass → Tiefmitten → Mitten → Hochmitten → Höhen)
        val bins = fft.size / 2
        val bandRanges = arrayOf(
            1..min(3, bins - 1),
            min(4, bins - 1)..min(8, bins - 1),
            min(9, bins - 1)..min(16, bins - 1),
            min(17, bins - 1)..min(30, bins - 1),
            min(31, bins - 1)..min(56, bins - 1)
        )
        var maxBand = 0f
        val next = FloatArray(5)
        for (band in 0 until 5) {
            val r = bandRanges[band]
            var sum = 0f
            var count = 0
            for (k in r) {
                val reIdx = k * 2
                val imIdx = reIdx + 1
                if (imIdx >= fft.size) break
                val mag = hypot(fft[reIdx].toDouble(), fft[imIdx].toDouble()).toFloat() / 90f
                sum += mag
                count++
            }
            val raw = if (count > 0) (sum / count).coerceIn(0f, 1f) else 0f
            // Sanftes Attack/Release für flüssige Apple-ähnliche Bewegung
            val prev = smoothed[band]
            val coeff = if (raw > prev) 0.58f else 0.24f
            val valSmooth = prev + (raw - prev) * coeff
            smoothed[band] = if (valSmooth < 0.03f) 0f else valSmooth
            next[band] = smoothed[band]
            if (next[band] > maxBand) maxBand = next[band]
        }
        hasSignal = maxBand > 0.08f
        lastLevels = next
    }

    fun stop() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        isActive = false
        hasSignal = false
        smoothed.fill(0f)
        lastLevels = FloatArray(5)
    }
}
