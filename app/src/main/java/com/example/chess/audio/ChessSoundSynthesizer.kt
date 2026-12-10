package com.example.chess.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class ChessSoundType {
    MOVE,
    CAPTURE,
    CASTLE,
    CHECK,
    PROMOTION,
    GAME_END
}

class ChessSoundSynthesizer {
    private val sampleRate = 22050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val movePcm: ShortArray by lazy { synthWoodClick(durationMs = 55, baseFreq = 240.0, accent = 0.65) }
    private val capturePcm: ShortArray by lazy { synthCaptureThud() }
    private val castlePcm: ShortArray by lazy { synthCastleDoubleClick() }
    private val checkPcm: ShortArray by lazy { synthCheckAlert() }
    private val promotionPcm: ShortArray by lazy { synthPromotionChime() }
    private val gameEndPcm: ShortArray by lazy { synthGameEndChord() }

    fun play(type: ChessSoundType, enabled: Boolean) {
        if (!enabled) return
        scope.launch {
            val pcm = when (type) {
                ChessSoundType.MOVE -> movePcm
                ChessSoundType.CAPTURE -> capturePcm
                ChessSoundType.CASTLE -> castlePcm
                ChessSoundType.CHECK -> checkPcm
                ChessSoundType.PROMOTION -> promotionPcm
                ChessSoundType.GAME_END -> gameEndPcm
            }
            playPcmSafe(pcm)
        }
    }

    private fun playPcmSafe(pcm: ShortArray) {
        runCatching {
            val byteLen = pcm.size * 2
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
                .setBufferSizeInBytes(byteLen)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            val sleepMs = (pcm.size * 1000L / sampleRate) + 30L
            Thread.sleep(sleepMs)
            track.stop()
            track.release()
        }
    }

    private fun synthWoodClick(durationMs: Int, baseFreq: Double, accent: Double): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        val out = ShortArray(count)
        val rng = Random(42)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 62.0)
            val body = sin(2.0 * PI * baseFreq * t) * 0.6 + sin(2.0 * PI * (baseFreq * 2.15) * t) * 0.3
            val click = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 190.0) * 0.35
            val sample = (body + click) * env * accent
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthCaptureThud(): ShortArray {
        val count = (sampleRate * 85) / 1000
        val out = ShortArray(count)
        val rng = Random(99)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 42.0)
            val low = sin(2.0 * PI * 145.0 * t) * 0.65
            val snap = sin(2.0 * PI * 420.0 * t) * exp(-t * 95.0) * 0.35
            val noise = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 130.0) * 0.4
            val sample = (low + snap + noise) * env * 0.78
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthCastleDoubleClick(): ShortArray {
        val first = synthWoodClick(48, 220.0, 0.62)
        val gap = (sampleRate * 25) / 1000
        val second = synthWoodClick(55, 290.0, 0.70)
        return ShortArray(first.size + gap + second.size).also { out ->
            first.copyInto(out, 0)
            second.copyInto(out, first.size + gap)
        }
    }

    private fun synthCheckAlert(): ShortArray {
        val count = (sampleRate * 140) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val freq = if (t < 0.065) 740.0 else 988.0
            val localT = if (t < 0.065) t else t - 0.065
            val env = exp(-localT * 26.0)
            val wave = sin(2.0 * PI * freq * t) * 0.65 + sin(2.0 * PI * freq * 1.5 * t) * 0.2
            out[i] = ((wave * env * 0.62).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthPromotionChime(): ShortArray {
        val count = (sampleRate * 180) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val freq = when {
                t < 0.06 -> 523.25
                t < 0.12 -> 659.25
                else -> 783.99
            }
            val env = exp(-t * 12.0)
            val sample = sin(2.0 * PI * freq * t) * env * 0.6
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthGameEndChord(): ShortArray {
        val count = (sampleRate * 320) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 7.5)
            val chord = (
                sin(2.0 * PI * 392.0 * t) * 0.35 +
                    sin(2.0 * PI * 493.88 * t) * 0.32 +
                    sin(2.0 * PI * 587.33 * t) * 0.33
                ) * env * 0.65
            out[i] = (chord.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
