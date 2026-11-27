package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.example.model.CueBehavior
import com.example.model.SceneCue
import com.example.model.SynthPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time stage audio engine combining a custom 44.1kHz PCM AudioTrack synthesizer
 * (smooth fade-in loops and crisp one-shot SFX) with MediaPlayer playback for user-uploaded MP3/WAV files.
 */
class StageAudioEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _activeCueIds = MutableStateFlow<Set<String>>(emptySet())
    val activeCueIds: StateFlow<Set<String>> = _activeCueIds.asStateFlow()

    @Volatile
    private var masterVolume: Float = 0.80f

    private val synthJobs = ConcurrentHashMap<String, Job>()
    private val mediaPlayers = ConcurrentHashMap<String, MediaPlayer>()
    private val mediaFadeJobs = ConcurrentHashMap<String, Job>()

    fun setMasterVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
        mediaPlayers.forEach { (_, player) ->
            runCatching {
                player.setVolume(masterVolume, masterVolume)
            }
        }
    }

    fun toggleCue(cue: SceneCue) {
        if (isPlaying(cue.id)) {
            stopCue(cue.id)
        } else {
            playCue(cue)
        }
    }

    fun isPlaying(cueId: String): Boolean = _activeCueIds.value.contains(cueId)

    fun playCue(cue: SceneCue) {
        stopCue(cue.id)
        _activeCueIds.update { it + cue.id }

        if (cue.isCustomFile && !cue.customAudioPath.isNullOrBlank()) {
            playCustomAudioFile(cue.id, cue.customAudioPath, cue.behavior == CueBehavior.LOOP)
        } else {
            val preset = cue.preset ?: SynthPreset.AMBIENT_DRONE
            playSynthPreset(cue.id, preset, cue.behavior)
        }
    }

    fun previewPreset(preset: SynthPreset, behavior: CueBehavior, previewId: String = "__preview__") {
        stopCue(previewId)
        _activeCueIds.update { it + previewId }
        playSynthPreset(previewId, preset, behavior)
    }

    fun stopCue(cueId: String) {
        synthJobs.remove(cueId)?.cancel()
        mediaFadeJobs.remove(cueId)?.cancel()
        mediaPlayers.remove(cueId)?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
        _activeCueIds.update { it - cueId }
    }

    fun stopAll() {
        val ids = _activeCueIds.value.toList()
        ids.forEach { stopCue(it) }
        synthJobs.values.forEach { it.cancel() }
        synthJobs.clear()
        mediaFadeJobs.values.forEach { it.cancel() }
        mediaFadeJobs.clear()
        mediaPlayers.values.forEach { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
        mediaPlayers.clear()
        _activeCueIds.value = emptySet()
    }

    fun release() {
        stopAll()
    }

    private fun playCustomAudioFile(cueId: String, filePath: String, isLooping: Boolean) {
        val file = File(filePath)
        if (!file.exists()) {
            _activeCueIds.update { it - cueId }
            return
        }

        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(file.absolutePath)
                this.isLooping = isLooping
                prepare()
                setVolume(0f, 0f)
                setOnCompletionListener {
                    if (!isLooping) {
                        stopCue(cueId)
                    }
                }
                setOnErrorListener { _, _, _ ->
                    stopCue(cueId)
                    true
                }
                start()
            }
            mediaPlayers[cueId] = player

            // Smooth 650ms fade-in for loops, faster 80ms ramp for SFX
            val fadeSteps = if (isLooping) 16 else 4
            val stepDelay = if (isLooping) 40L else 20L
            mediaFadeJobs[cueId] = scope.launch {
                for (step in 1..fadeSteps) {
                    if (!isActive) break
                    val factor = step.toFloat() / fadeSteps.toFloat()
                    val vol = (masterVolume * factor).coerceIn(0f, 1f)
                    runCatching { player.setVolume(vol, vol) }
                    delay(stepDelay)
                }
            }
        }.onFailure {
            _activeCueIds.update { it - cueId }
        }
    }

    private fun playSynthPreset(cueId: String, preset: SynthPreset, behavior: CueBehavior) {
        val job = scope.launch {
            val sampleRate = 44100
            val bufferFrames = 2048
            val minBufBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(bufferFrames * 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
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
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(minBufBytes * 2)
                .build()

            val buffer = ShortArray(bufferFrames)
            val isOneShot = behavior == CueBehavior.SFX
            val sfxDurationSeconds = when (preset) {
                SynthPreset.WOOD_KNOCK -> 1.15
                SynthPreset.STAGE_ALERT -> 1.80
                SynthPreset.LOW_RUMBLE -> 2.40
                SynthPreset.SUDDEN_STING -> 1.65
                else -> 2.00
            }
            val maxSamples = if (isOneShot) (sampleRate * sfxDurationSeconds).toLong() else Long.MAX_VALUE
            val fadeInSamples = (sampleRate * (if (isOneShot) 0.015 else 0.75)).toDouble()

            var sampleIndex = 0L
            var lpFilter1 = 0.0
            var lpFilter2 = 0.0
            var pinkB0 = 0.0
            var pinkB1 = 0.0
            var pinkB2 = 0.0
            val rng = Random(cueId.hashCode())

            try {
                track.play()
                while (isActive && sampleIndex < maxSamples) {
                    var framesToWrite = 0
                    for (i in 0 until bufferFrames) {
                        if (sampleIndex >= maxSamples) break
                        val t = sampleIndex.toDouble() / sampleRate.toDouble()
                        val fadeIn = (sampleIndex.toDouble() / fadeInSamples).coerceIn(0.0, 1.0)

                        val raw = when (preset) {
                            SynthPreset.AMBIENT_DRONE -> {
                                val breath = 0.78 + 0.22 * sin(2.0 * PI * 0.14 * t)
                                val base = sin(2.0 * PI * 110.0 * t) * 0.42
                                val fifth = sin(2.0 * PI * 164.81 * t + 0.3) * 0.26
                                val octave = sin(2.0 * PI * 220.0 * t + 0.7) * 0.16
                                val shimmer = sin(2.0 * PI * 329.63 * t) * (0.07 + 0.05 * sin(2.0 * PI * 0.21 * t))
                                (base + fifth + octave + shimmer) * breath * 0.55
                            }

                            SynthPreset.NIGHT_WIND -> {
                                val white = rng.nextDouble() * 2.0 - 1.0
                                pinkB0 = 0.997 * pinkB0 + white * 0.029
                                pinkB1 = 0.985 * pinkB1 + white * 0.032
                                val pink = (pinkB0 + pinkB1) * 1.4
                                val gust = 0.35 + 0.65 * (0.5 + 0.5 * sin(2.0 * PI * 0.16 * t))
                                val cutoff = 0.02 + 0.05 * gust
                                lpFilter1 += cutoff * (pink - lpFilter1)
                                lpFilter2 += (cutoff * 0.85) * (lpFilter1 - lpFilter2)
                                val whistle = sin(2.0 * PI * (310.0 + 45.0 * sin(2.0 * PI * 0.11 * t)) * t) * 0.04 * gust
                                (lpFilter2 * 1.6 + whistle) * (0.45 + 0.55 * gust)
                            }

                            SynthPreset.STEADY_RAIN -> {
                                val white = rng.nextDouble() * 2.0 - 1.0
                                pinkB0 = 0.992 * pinkB0 + white * 0.04
                                pinkB1 = 0.96 * pinkB1 + white * 0.07
                                pinkB2 = 0.82 * pinkB2 + white * 0.16
                                val rainBed = (pinkB0 * 0.35 + pinkB1 * 0.45 + pinkB2 * 0.35)
                                lpFilter1 += 0.22 * (rainBed - lpFilter1)
                                val droplet = if (rng.nextDouble() < 0.0025) (rng.nextDouble() * 0.22) else 0.0
                                (lpFilter1 * 0.65 + droplet) * 0.75
                            }

                            SynthPreset.SUSPENSE_PULSE -> {
                                // ~82 BPM tense pulse
                                val beatPeriod = 60.0 / 82.0
                                val beatPhase = (t % beatPeriod) / beatPeriod
                                val pulseEnv = exp(-beatPhase * 4.8)
                                val sub = sin(2.0 * PI * 55.0 * t) * (0.35 + 0.65 * pulseEnv)
                                val sub2 = sin(2.0 * PI * 58.5 * t) * 0.25
                                val eerie = sin(2.0 * PI * 466.16 * t) * (0.04 + 0.04 * sin(2.0 * PI * 0.3 * t))
                                (sub * 0.65 + sub2 + eerie) * 0.65
                            }

                            SynthPreset.HOPEFUL_PAD -> {
                                val swell = 0.75 + 0.25 * sin(2.0 * PI * 0.18 * t)
                                val c3 = sin(2.0 * PI * 130.81 * t) * 0.32
                                val g3 = sin(2.0 * PI * 196.00 * t) * 0.24
                                val d4 = sin(2.0 * PI * 293.66 * t) * 0.18
                                val e4 = sin(2.0 * PI * 329.63 * t) * 0.14
                                val b4 = sin(2.0 * PI * 493.88 * t) * 0.07
                                (c3 + g3 + d4 + e4 + b4) * swell * 0.58
                            }

                            SynthPreset.SORROW_STRINGS -> {
                                val vibrato = 1.0 + 0.004 * sin(2.0 * PI * 4.8 * t)
                                val swell = 0.7 + 0.3 * sin(2.0 * PI * 0.13 * t)
                                val a2 = sin(2.0 * PI * 110.0 * vibrato * t) * 0.36
                                val c3 = sin(2.0 * PI * 130.81 * vibrato * t) * 0.24
                                val e3 = sin(2.0 * PI * 164.81 * vibrato * t) * 0.22
                                val b3 = sin(2.0 * PI * 246.94 * vibrato * t) * 0.12
                                (a2 + c3 + e3 + b3) * swell * 0.60
                            }

                            SynthPreset.WOOD_KNOCK -> {
                                // Triple crisp stage door knock at 0.0s, 0.26s, 0.54s
                                var hit = 0.0
                                val tapTimes = doubleArrayOf(0.0, 0.26, 0.54)
                                for (tapStart in tapTimes) {
                                    val dt = t - tapStart
                                    if (dt in 0.0..0.22) {
                                        val env = exp(-dt * 28.0)
                                        val bodyFreq = 165.0 + 180.0 * exp(-dt * 45.0)
                                        val body = sin(2.0 * PI * bodyFreq * dt) * 0.75
                                        val snap = (rng.nextDouble() * 2.0 - 1.0) * exp(-dt * 95.0) * 0.45
                                        hit += (body + snap) * env
                                    }
                                }
                                hit * 0.85
                            }

                            SynthPreset.STAGE_ALERT -> {
                                val env = exp(-t * 2.7)
                                val f1 = sin(2.0 * PI * 587.33 * t) * 0.45
                                val f2 = sin(2.0 * PI * 880.00 * t) * 0.25
                                val f3 = sin(2.0 * PI * 1479.98 * t) * 0.18 * exp(-t * 4.5)
                                val f4 = sin(2.0 * PI * 2349.32 * t) * 0.08 * exp(-t * 7.0)
                                (f1 + f2 + f3 + f4) * env * 0.80
                            }

                            SynthPreset.LOW_RUMBLE -> {
                                val env = exp(-t * 1.45)
                                val white = rng.nextDouble() * 2.0 - 1.0
                                lpFilter1 += 0.035 * (white - lpFilter1)
                                val dropFreq = 38.0 + 58.0 * exp(-t * 5.0)
                                val boom = sin(2.0 * PI * dropFreq * t) * 0.75 * exp(-t * 2.2)
                                val sub = sin(2.0 * PI * 42.0 * t) * 0.35
                                (boom + sub + lpFilter1 * 0.9) * env * 0.88
                            }

                            SynthPreset.SUDDEN_STING -> {
                                val env = exp(-t * 2.4)
                                val attack = (1.0 - exp(-t * 120.0))
                                val brass1 = sin(2.0 * PI * 220.0 * t) * 0.35
                                val brass2 = sin(2.0 * PI * 233.08 * t) * 0.30 // minor 2nd tension
                                val tritone = sin(2.0 * PI * 311.13 * t) * 0.25
                                val high = sin(2.0 * PI * 622.25 * t) * 0.16
                                val noise = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 20.0) * 0.25
                                (brass1 + brass2 + tritone + high + noise) * env * attack * 0.85
                            }
                        }

                        val tailFade = if (isOneShot && maxSamples - sampleIndex < 1000) {
                            (maxSamples - sampleIndex).toDouble() / 1000.0
                        } else {
                            1.0
                        }

                        val scaled = (raw * fadeIn * tailFade * masterVolume.toDouble())
                            .coerceIn(-0.98, 0.98)
                        buffer[i] = (scaled * Short.MAX_VALUE).toInt().toShort()
                        sampleIndex++
                        framesToWrite++
                    }

                    if (framesToWrite > 0 && isActive) {
                        track.write(buffer, 0, framesToWrite)
                    }
                }
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
                if (isOneShot || !isActive) {
                    synthJobs.remove(cueId)
                    _activeCueIds.update { it - cueId }
                }
            }
        }
        synthJobs[cueId] = job
    }
}
