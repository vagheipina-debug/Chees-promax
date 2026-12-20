package com.example.ui.visualizer

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class ComicMusicMood {
    IDLE,
    OPENING_MIDGAME,
    PUZZLE_TENSION,
    SACRIFICE_DRAMA,
    FINALE_SWELL
}

/**
 * 100% offline procedural PCM audio engine for the Comic Match Visualizer.
 * Synthesizes dynamic background music (piano, string pad, percussion, tension pulse, finale swell)
 * plus crisp tactile SFX (wooden move thuds, capture impacts, check stings, whooshes, countdown ticks,
 * melodic reply chimes, and the victory sub-bass drop + triumphant chord).
 */
class ComicAudioEngine {
    private val sampleRate = 22050
    private val muted = AtomicBoolean(false)
    private val released = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val currentMood = AtomicReference(ComicMusicMood.IDLE)

    private var musicThread: Thread? = null
    private val musicRunning = AtomicBoolean(false)
    private var musicTrack: AudioTrack? = null

    fun setMuted(isMuted: Boolean) {
        muted.set(isMuted)
    }

    fun isMuted(): Boolean = muted.get()

    fun setMood(mood: ComicMusicMood) {
        currentMood.set(mood)
        if (mood != ComicMusicMood.IDLE && !released.get()) {
            ensureMusicStarted()
        }
    }

    fun pause() {
        paused.set(true)
    }

    fun resume() {
        paused.set(false)
    }

    fun release() {
        if (released.getAndSet(true)) return
        musicRunning.set(false)
        try {
            musicThread?.interrupt()
        } catch (_: Throwable) {
        }
        musicThread = null
        try {
            musicTrack?.pause()
            musicTrack?.flush()
            musicTrack?.release()
        } catch (_: Throwable) {
        }
        musicTrack = null
    }

    // --- One-shot Tactile & Cinematic SFX ---

    fun playWoodMove() = playOneShotAsync {
        val len = (sampleRate * 0.085).toInt()
        val buf = ShortArray(len)
        val rng = Random(7)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            // Woody resonant body + crisp transient tap
            val body = sin(2.0 * PI * (195.0 - 95.0 * t * 6.0).coerceAtLeast(85.0) * t) * exp(-t * 48.0)
            val click = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 210.0) * 0.55
            val overtone = sin(2.0 * PI * 460.0 * t) * exp(-t * 85.0) * 0.25
            buf[i] = clampToShort((body * 0.72 + click + overtone) * 0.62)
        }
        buf
    }

    fun playCaptureHit() = playOneShotAsync {
        val len = (sampleRate * 0.19).toInt()
        val buf = ShortArray(len)
        val rng = Random(42)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            // Punchy sub thump + crisp crack
            val sub = sin(2.0 * PI * (150.0 * exp(-t * 14.0) + 46.0) * t) * exp(-t * 22.0)
            val snap = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 95.0) * 0.7
            val wood = sin(2.0 * PI * 320.0 * t) * exp(-t * 40.0) * 0.35
            buf[i] = clampToShort((sub * 0.85 + snap * 0.55 + wood) * 0.72)
        }
        buf
    }

    fun playCheckSting() = playOneShotAsync {
        val len = (sampleRate * 0.42).toInt()
        val buf = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            // Sharp orchestral riser + dissonant tension fifth/tritone sting
            val f1 = 440.0 + 38.0 * (1.0 - exp(-t * 10.0))
            val f2 = 622.25 // Eb5 tritone edge
            val f3 = 880.0
            val env = (1.0 - exp(-t * 85.0)) * exp(-t * 5.2)
            val wave = sin(2.0 * PI * f1 * t) * 0.45 +
                sin(2.0 * PI * f2 * t) * 0.30 +
                sin(2.0 * PI * f3 * t) * 0.25
            buf[i] = clampToShort(wave * env * 0.55)
        }
        buf
    }

    fun playBannerWhoosh() = playOneShotAsync {
        val len = (sampleRate * 0.24).toInt()
        val buf = ShortArray(len)
        val rng = Random(19)
        var lp = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val p = (i.toDouble() / len).coerceIn(0.0, 1.0)
            // Sweeping bandpass-like filtered noise
            val env = sin(p * PI) * (1.0 - p * 0.15)
            val cutoff = 0.06 + 0.48 * sin(p * PI)
            val white = rng.nextDouble() * 2.0 - 1.0
            lp += cutoff * (white - lp)
            val tone = sin(2.0 * PI * (180.0 + 620.0 * p) * t) * 0.18
            buf[i] = clampToShort((lp * 0.85 + tone) * env * 0.58)
        }
        buf
    }

    fun playWipeWhoosh() = playOneShotAsync {
        val len = (sampleRate * 0.34).toInt()
        val buf = ShortArray(len)
        val rng = Random(99)
        var lp = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val p = (i.toDouble() / len).coerceIn(0.0, 1.0)
            val env = sin(p * PI)
            val cutoff = 0.05 + 0.65 * sin(p * PI)
            lp += cutoff * ((rng.nextDouble() * 2.0 - 1.0) - lp)
            val zing = sin(2.0 * PI * (130.0 + 780.0 * p * p) * t) * 0.24
            buf[i] = clampToShort((lp * 0.8 + zing) * env * 0.62)
        }
        buf
    }

    fun playCountdownTick(highPitch: Boolean = true) = playOneShotAsync {
        val len = (sampleRate * 0.095).toInt()
        val buf = ShortArray(len)
        val freq = if (highPitch) 1180.0 else 880.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = (1.0 - exp(-t * 280.0)) * exp(-t * 36.0)
            val sig = sin(2.0 * PI * freq * t) * 0.72 + sin(2.0 * PI * freq * 2.0 * t) * 0.20
            buf[i] = clampToShort(sig * env * 0.42)
        }
        buf
    }

    fun playReplyChime(stepIndex: Int) = playOneShotAsync {
        // Ascending pentatonic sparkle notes (C5, E5, G5, A5, C6)
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 880.0, 1046.5)
        val freq = notes[stepIndex.coerceIn(0, notes.lastIndex)]
        val len = (sampleRate * 0.24).toInt()
        val buf = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val env = (1.0 - exp(-t * 140.0)) * exp(-t * 11.0)
            val bell = sin(2.0 * PI * freq * t) * 0.65 +
                sin(2.0 * PI * freq * 2.0 * t) * 0.22 +
                sin(2.0 * PI * freq * 3.0 * t) * 0.10
            buf[i] = clampToShort(bell * env * 0.36)
        }
        buf
    }

    fun playVictorySting() = playOneShotAsync {
        // Deep sub-bass drop + shimmering triumphant C major add9 chord swell
        val len = (sampleRate * 1.35).toInt()
        val buf = ShortArray(len)
        val chord = doubleArrayOf(261.63, 329.63, 392.00, 523.25, 587.33, 659.25)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val subFreq = 110.0 * exp(-t * 3.2) + 38.0
            val subEnv = exp(-t * 2.1) * (1.0 - exp(-t * 60.0))
            val sub = sin(2.0 * PI * subFreq * t) * subEnv * 0.55

            val chordEnv = (1.0 - exp(-t * 9.0)) * exp(-t * 1.55)
            var shimmer = 0.0
            for ((idx, f) in chord.withIndex()) {
                val detune = if (idx % 2 == 0) 1.002 else 0.998
                shimmer += sin(2.0 * PI * f * t) + sin(2.0 * PI * f * detune * t) * 0.35
            }
            shimmer = (shimmer / (chord.size * 1.35)) * chordEnv * 0.65
            buf[i] = clampToShort((sub + shimmer) * 0.72)
        }
        buf
    }

    // --- Dynamic Procedural Background Music Loop ---

    private fun ensureMusicStarted() {
        if (musicRunning.getAndSet(true)) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            musicRunning.set(false)
            return
        }

        musicTrack = track
        try {
            track.play()
        } catch (_: Throwable) {
            musicRunning.set(false)
            return
        }

        musicThread = Thread({
            val chunkSamples = 1024
            val pcm = ShortArray(chunkSamples)
            var globalSample = 0L
            val rng = Random(2026)

            // Minor hero progression: Cm - Ab - Bb - G
            val pianoArp = arrayOf(
                doubleArrayOf(261.63, 311.13, 392.00, 523.25),
                doubleArrayOf(207.65, 261.63, 311.13, 415.30),
                doubleArrayOf(233.08, 293.66, 349.23, 466.16),
                doubleArrayOf(196.00, 246.94, 293.66, 392.00)
            )
            val bassRoots = doubleArrayOf(65.41, 51.91, 58.27, 49.00)
            val dramaChords = arrayOf(
                doubleArrayOf(130.81, 155.56, 196.00, 311.13),
                doubleArrayOf(116.54, 146.83, 174.61, 293.66)
            )
            val finaleChord = doubleArrayOf(130.81, 196.00, 261.63, 329.63, 392.00)

            while (musicRunning.get() && !released.get()) {
                if (muted.get() || paused.get() || currentMood.get() == ComicMusicMood.IDLE) {
                    try {
                        Thread.sleep(60L)
                    } catch (_: InterruptedException) {
                        break
                    }
                    continue
                }

                val mood = currentMood.get()
                val beatsPerSec = when (mood) {
                    ComicMusicMood.OPENING_MIDGAME -> 2.10
                    ComicMusicMood.PUZZLE_TENSION -> 1.60
                    ComicMusicMood.SACRIFICE_DRAMA -> 1.25
                    ComicMusicMood.FINALE_SWELL -> 0.85
                    ComicMusicMood.IDLE -> 1.0
                }
                val samplesPerBeat = (sampleRate / beatsPerSec).toLong().coerceAtLeast(1L)

                for (i in 0 until chunkSamples) {
                    val s = globalSample + i
                    val t = s.toDouble() / sampleRate
                    val beatIdx = s / samplesPerBeat
                    val beatPos = (s % samplesPerBeat).toDouble() / samplesPerBeat // 0..1
                    val barIdx = ((beatIdx / 4) % 4).toInt()
                    val stepInBar = (beatIdx % 4).toInt()

                    var sample = 0.0
                    when (mood) {
                        ComicMusicMood.OPENING_MIDGAME -> {
                            // Punchy kick on beats 0 & 2, subtle hat on every beat
                            val kick = if (stepInBar == 0 || stepInBar == 2) {
                                sin(2.0 * PI * (120.0 * exp(-beatPos * 18.0) + 46.0) * beatPos * 0.45) *
                                    exp(-beatPos * 11.0) * 0.34
                            } else 0.0
                            val hat = (rng.nextDouble() * 2.0 - 1.0) * exp(-beatPos * 26.0) * 0.055

                            // Rhythmic piano arpeggio
                            val arpFreq = pianoArp[barIdx][stepInBar]
                            val piano = (sin(2.0 * PI * arpFreq * t) + 0.25 * sin(4.0 * PI * arpFreq * t)) *
                                exp(-beatPos * 5.2) * 0.14

                            // Warm orchestral string pad
                            val root = bassRoots[barIdx]
                            val pad = (sin(2.0 * PI * root * 2.0 * t) +
                                0.5 * sin(2.0 * PI * root * 3.0 * t)) * 0.095
                            sample = kick + hat + piano + pad
                        }

                        ComicMusicMood.PUZZLE_TENSION -> {
                            // Minimalist tense pulsing heartbeat + eerie high pedal
                            val pulse = sin(2.0 * PI * 55.0 * t) * exp(-beatPos * 9.5) * 0.32
                            val highPedal = sin(2.0 * PI * 622.25 * t) * (0.025 + 0.015 * sin(2.0 * PI * 1.4 * t))
                            sample = pulse + highPedal
                        }

                        ComicMusicMood.SACRIFICE_DRAMA -> {
                            // Reverberant dramatic piano chords + low string drone
                            val chord = dramaChords[barIdx % dramaChords.size]
                            var ch = 0.0
                            val hitEnv = exp(-beatPos * 2.8)
                            for (f in chord) {
                                ch += sin(2.0 * PI * f * t) + 0.22 * sin(2.0 * PI * f * 2.0 * t)
                            }
                            ch = (ch / chord.size) * hitEnv * 0.26
                            val drone = sin(2.0 * PI * 65.41 * t) * 0.16
                            sample = ch + drone
                        }

                        ComicMusicMood.FINALE_SWELL -> {
                            // Warm emotional C major swell
                            val swell = 0.65 + 0.35 * sin(2.0 * PI * 0.22 * t)
                            var ch = 0.0
                            for (f in finaleChord) {
                                ch += sin(2.0 * PI * f * t) * 0.5 + sin(2.0 * PI * f * 1.003 * t) * 0.25
                            }
                            sample = (ch / finaleChord.size) * swell * 0.28
                        }

                        ComicMusicMood.IDLE -> sample = 0.0
                    }

                    pcm[i] = clampToShort(sample * 0.42) // Gentle bed under SFX
                }
                globalSample += chunkSamples
                try {
                    track.write(pcm, 0, chunkSamples)
                } catch (_: Throwable) {
                    break
                }
            }
        }, "ComicAudioMusicThread").apply {
            isDaemon = true
            start()
        }
    }

    private fun playOneShotAsync(generator: () -> ShortArray) {
        if (muted.get() || released.get() || paused.get()) return
        Thread({
            try {
                val samples = generator()
                val byteSize = samples.size * 2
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
                    .setBufferSizeInBytes(byteSize.coerceAtLeast(1024))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                val durationMs = (samples.size * 1000L / sampleRate) + 45L
                Thread.sleep(durationMs)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Swallow audio errors gracefully on devices without audio sink
            }
        }).apply {
            isDaemon = true
            start()
        }
    }

    private fun clampToShort(value: Double): Short {
        val clamped = value.coerceIn(-0.98, 0.98)
        return (clamped * 32767.0).toInt().toShort()
    }
}
