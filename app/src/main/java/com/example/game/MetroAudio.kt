package com.example.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class MetroAudio {
    @Volatile
    var isMuted: Boolean = false

    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050

    fun playCoin(combo: Int = 1) {
        if (isMuted) return
        val pitchBoost = (combo.coerceAtMost(12) - 1) * 35f
        playTone(freqStart = 880f + pitchBoost, freqEnd = 1320f + pitchBoost, durationMs = 75, volume = 0.22f)
    }

    fun playSwipe() {
        if (isMuted) return
        playTone(freqStart = 320f, freqEnd = 190f, durationMs = 55, volume = 0.14f)
    }

    fun playJump() {
        if (isMuted) return
        playTone(freqStart = 280f, freqEnd = 620f, durationMs = 110, volume = 0.20f)
    }

    fun playPowerUp() {
        if (isMuted) return
        executor.execute {
            runCatching {
                playSyncTone(523.25f, 659.25f, 70, 0.22f)
                playSyncTone(659.25f, 783.99f, 70, 0.22f)
                playSyncTone(783.99f, 1046.5f, 120, 0.25f)
            }
        }
    }

    fun playShieldBreak() {
        if (isMuted) return
        playTone(freqStart = 640f, freqEnd = 160f, durationMs = 180, volume = 0.28f)
    }

    fun playCrash() {
        if (isMuted) return
        playTone(freqStart = 180f, freqEnd = 55f, durationMs = 260, volume = 0.35f)
    }

    private fun playTone(freqStart: Float, freqEnd: Float, durationMs: Int, volume: Float) {
        executor.execute {
            runCatching {
                playSyncTone(freqStart, freqEnd, durationMs, volume)
            }
        }
    }

    private fun playSyncTone(freqStart: Float, freqEnd: Float, durationMs: Int, volume: Float) {
        val numSamples = (sampleRate * durationMs) / 1000
        if (numSamples <= 0) return
        val buffer = ShortArray(numSamples)
        var phase = 0.0
        for (i in 0 until numSamples) {
            val t = i.toFloat() / numSamples
            val freq = freqStart + (freqEnd - freqStart) * t
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-4.2 * t).toFloat()
            val sample = (sin(phase) * env * volume * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[i] = sample.toShort()
        }

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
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
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(buffer.size * 2)
            .build()

        try {
            track.write(buffer, 0, buffer.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 10L)
        } finally {
            track.release()
        }
    }

    fun release() {
        executor.shutdownNow()
    }
}
