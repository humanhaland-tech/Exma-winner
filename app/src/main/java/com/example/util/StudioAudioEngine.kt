package com.example.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Procedural PCM Audio SFX Engine (zero external audio files).
 * Generates crisp studio clicks, success chimes, wrong-answer thuds,
 * heart-break tones, and final-10s viva countdown ticks.
 */
class StudioAudioEngine {

    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    var muted: Boolean = false

    fun playClick() {
        if (muted) return
        playAsync {
            synthesizeAndPlay(
                durationMs = 28,
                amplitude = 0.22f
            ) { t, _ ->
                sin(2.0 * PI * 980.0 * t) * exp(-t * 95.0)
            }
        }
    }

    fun playSuccessChime() {
        if (muted) return
        playAsync {
            synthesizeAndPlay(
                durationMs = 240,
                amplitude = 0.28f
            ) { t, dur ->
                val env = exp(-t * 9.5)
                val f1 = if (t < dur * 0.45) 659.25 else 880.0
                val f2 = if (t < dur * 0.45) 987.77 else 1318.5
                (0.65 * sin(2.0 * PI * f1 * t) + 0.35 * sin(2.0 * PI * f2 * t)) * env
            }
        }
    }

    fun playWrongThud() {
        if (muted) return
        playAsync {
            synthesizeAndPlay(
                durationMs = 190,
                amplitude = 0.34f
            ) { t, _ ->
                val freq = 155.0 - 65.0 * (t / 0.19)
                sin(2.0 * PI * freq * t) * exp(-t * 14.0)
            }
        }
    }

    fun playHeartBreak() {
        if (muted) return
        playAsync {
            synthesizeAndPlay(
                durationMs = 310,
                amplitude = 0.35f
            ) { t, dur ->
                val env = exp(-t * 8.0)
                val freq = when {
                    t < dur * 0.35 -> 330.0
                    t < dur * 0.7 -> 233.08
                    else -> 146.83
                }
                (0.75 * sin(2.0 * PI * freq * t) + 0.25 * sin(2.0 * PI * freq * 1.5 * t)) * env
            }
        }
    }

    fun playVivaTick(urgent: Boolean = true) {
        if (muted) return
        playAsync {
            val baseFreq = if (urgent) 1280.0 else 860.0
            synthesizeAndPlay(
                durationMs = 45,
                amplitude = if (urgent) 0.28f else 0.18f
            ) { t, _ ->
                sin(2.0 * PI * baseFreq * t) * exp(-t * 75.0)
            }
        }
    }

    fun playVictory() {
        if (muted) return
        playAsync {
            synthesizeAndPlay(
                durationMs = 420,
                amplitude = 0.30f
            ) { t, dur ->
                val env = exp(-t * 4.5)
                val freq = when {
                    t < dur * 0.33 -> 523.25
                    t < dur * 0.66 -> 659.25
                    else -> 1046.50
                }
                (0.7 * sin(2.0 * PI * freq * t) + 0.3 * sin(2.0 * PI * freq * 2.0 * t)) * env
            }
        }
    }

    fun release() {
        executor.shutdownNow()
    }

    private fun playAsync(block: () -> Unit) {
        try {
            executor.execute {
                try {
                    block()
                } catch (_: Throwable) {
                    // Ignore audio hardware failures gracefully on headless/emulated sinks
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun synthesizeAndPlay(
        durationMs: Int,
        amplitude: Float,
        sampleFn: (timeSeconds: Double, durationSeconds: Double) -> Double
    ) {
        val sampleRate = 22050
        val numSamples = (sampleRate * durationMs) / 1000
        if (numSamples <= 0) return

        val pcm = ShortArray(numSamples)
        val durationSec = durationMs / 1000.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val raw = sampleFn(t, durationSec) * amplitude
            val clamped = raw.coerceIn(-1.0, 1.0)
            pcm[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
        }

        val bufferSize = maxOf(
            pcm.size * 2,
            AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        )

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 30L)
        } finally {
            try {
                track.stop()
            } catch (_: Throwable) {
            }
            track.release()
        }
    }
}
