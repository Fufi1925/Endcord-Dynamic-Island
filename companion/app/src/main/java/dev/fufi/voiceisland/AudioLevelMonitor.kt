package dev.fufi.voiceisland

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import kotlin.math.hypot
import kotlin.math.min

/**
 * Optionale lokale 6-Band-FFT-Auswertung über android.media.audiofx.Visualizer(0)
 * (Ausgabe-Mix, z. B. fremde Stimmen im Call).
 *
 * Datenschutz: Es wird NICHTS aufgenommen, gespeichert oder gesendet.
 * Es werden ausschließlich 6 geglättete Frequenz-Pegel (0f..1f) im RAM berechnet.
 */
class AudioLevelMonitor(private val context: Context) {
    private var visualizer: Visualizer? = null

    @Volatile
    var isActive: Boolean = false
        private set

    @Volatile
    var lastLevels: FloatArray = FloatArray(6)
        private set

    @Volatile
    var hasSignal: Boolean = false
        private set

    private val smoothed = FloatArray(6)

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun start(): Boolean {
        if (isActive) return true
        if (!hasPermission()) return false
        return runCatching {
            visualizer = Visualizer(0)
            visualizer!!.apply {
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
                    Visualizer.getMaxCaptureRate(),
                    false,
                    true
                )
                enabled = true
            }
            check(visualizer?.enabled == true)
            isActive = true
            true
        }.getOrElse {
            stop()
            false
        }
    }

    private fun processFft(fft: ByteArray) {
        // 6 logarithmisch angelehnte Frequenzbänder (Bass → Höhen) für Apple-6-Pillen-Waveform
        val bins = fft.size / 2
        val bandRanges = arrayOf(
            1..min(2, bins - 1),
            min(3, bins - 1)..min(5, bins - 1),
            min(6, bins - 1)..min(10, bins - 1),
            min(11, bins - 1)..min(18, bins - 1),
            min(19, bins - 1)..min(32, bins - 1),
            min(33, bins - 1)..min(56, bins - 1)
        )
        var maxBand = 0f
        val next = FloatArray(6)
        for (band in 0 until 6) {
            val r = bandRanges[band]
            var sum = 0f
            var count = 0
            for (k in r) {
                val reIdx = k * 2
                val imIdx = reIdx + 1
                if (imIdx >= fft.size) break
                val mag = hypot(fft[reIdx].toDouble(), fft[imIdx].toDouble()).toFloat() / 82f
                sum += mag
                count++
            }
            val raw = if (count > 0) (sum / count).coerceIn(0f, 1f) else 0f
            val prev = smoothed[band]
            val coeff = if (raw > prev) 0.65f else 0.28f
            val valSmooth = prev + (raw - prev) * coeff
            smoothed[band] = if (valSmooth < 0.03f) 0f else valSmooth
            next[band] = smoothed[band]
            if (next[band] > maxBand) maxBand = next[band]
        }
        hasSignal = maxBand > 0.07f
        lastLevels = next
    }

    fun stop() {
        runCatching {
            visualizer?.enabled = false
        }
        runCatching { visualizer?.release() }
        visualizer = null
        isActive = false
        hasSignal = false
        smoothed.fill(0f)
        lastLevels = FloatArray(6)
    }
}
