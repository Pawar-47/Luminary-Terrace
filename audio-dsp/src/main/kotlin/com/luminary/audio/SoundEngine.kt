package com.luminary.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class SoundCategory { SFX, MUSIC }

enum class SoundEvent(val category: SoundCategory) {
    UI_TAP(SoundCategory.SFX),
    STONE_SLIDE(SoundCategory.SFX),
    BRONZE_ROTATE(SoundCategory.SFX),
    WATER_FLOW(SoundCategory.SFX),
    UNDO(SoundCategory.SFX),
    RESET(SoundCategory.SFX),
    HARMONIC(SoundCategory.MUSIC),
    SOLVED(SoundCategory.MUSIC)
}

/**
 * A small procedural synth: every sound is rendered once to PCM, then mixed on
 * an audio-priority thread. There are no audio assets, no network calls and no
 * third-party DSP library.
 */
class SoundEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val sampleRate = 48_000
    private val blockSize = 1024

    private val pentatonic = floatArrayOf(
        261.63f, 293.66f, 329.63f, 392.00f, 440.00f,
        523.25f, 587.33f, 659.25f, 783.99f
    )

    private val clips: Map<SoundEvent, ShortArray> = SoundEvent.entries.associateWith { render(it) }
    private val pending = ConcurrentLinkedQueue<Voice>()
    private val active = ArrayDeque<Voice>()
    private val running = AtomicBoolean(true)

    @Volatile
    private var sfxGain = 0.8f

    @Volatile
    private var musicGain = 0.7f

    @Volatile
    private var sfxMuted = false

    @Volatile
    private var musicMuted = false

    @Volatile
    private var ducked = false

    @Volatile
    private var focused = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        onFocusChanged(change)
    }

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .setAcceptsDelayedFocusGain(false)
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener(focusListener)
        .build()

    private val track: AudioTrack = createTrack()
    private val worker: Thread

    init {
        focused = audioManager?.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        try {
            track.play()
        } catch (_: IllegalStateException) {
        }
        worker = Thread { mixLoop() }.apply {
            name = "LuminaryAudio"
            isDaemon = true
            start()
        }
    }

    fun play(event: SoundEvent, velocity: Float = 0.8f) {
        if (!running.get()) return
        if (!focused) {
            focused = audioManager?.requestAudioFocus(focusRequest) ==
                AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if (!focused) return
        }
        val category = event.category
        if (category == SoundCategory.SFX && sfxMuted) return
        if (category == SoundCategory.MUSIC && musicMuted) return

        var gain = if (category == SoundCategory.SFX) sfxGain else musicGain
        if (category == SoundCategory.MUSIC && ducked) gain *= 0.25f
        gain *= velocity.coerceIn(0f, 1f)
        if (gain <= 0.001f) return
        pending.add(Voice(clips.getValue(event), gain))
    }

    fun setSfxVolume(volume: Float) {
        sfxGain = volume.coerceIn(0f, 1f)
    }

    fun setMusicVolume(volume: Float) {
        musicGain = volume.coerceIn(0f, 1f)
    }

    fun setSfxMuted(muted: Boolean) {
        sfxMuted = muted
    }

    fun setMusicMuted(muted: Boolean) {
        musicMuted = muted
    }

    fun release() {
        if (!running.compareAndSet(true, false)) return
        try {
            track.pause()
            track.flush()
        } catch (_: IllegalStateException) {
        }
        worker.join(400)
        try {
            track.stop()
        } catch (_: IllegalStateException) {
        }
        track.release()
        audioManager?.abandonAudioFocusRequest(focusRequest)
    }

    private fun onFocusChanged(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                focused = true
                ducked = false
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                ducked = true
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS -> {
                focused = false
                ducked = false
            }
        }
    }

    private fun createTrack(): AudioTrack {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val minimumBuffer = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(format)
            .setBufferSizeInBytes(minimumBuffer * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun mixLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val mix = FloatArray(blockSize)
        val output = ShortArray(blockSize)

        while (running.get()) {
            mix.fill(0f)
            while (true) {
                val voice = pending.poll() ?: break
                active.addLast(voice)
            }

            val iterator = active.iterator()
            while (iterator.hasNext()) {
                val voice = iterator.next()
                if (playInto(voice, mix)) iterator.remove()
            }

            for (i in output.indices) {
                val sample = (mix[i] * 32767f).toInt().coerceIn(-32768, 32767)
                output[i] = sample.toShort()
            }

            if (!running.get()) break
            try {
                track.write(output, 0, output.size)
            } catch (_: IllegalStateException) {
                break
            }
        }
    }

    private fun playInto(voice: Voice, mix: FloatArray): Boolean {
        val clip = voice.clip
        if (voice.position >= clip.size) return true
        var index = 0
        while (index < mix.size && voice.position < clip.size) {
            mix[index] += (clip[voice.position].toFloat() / 32768f) * voice.gain
            voice.position += 1
            index += 1
        }
        return voice.position >= clip.size
    }

    private fun render(event: SoundEvent): ShortArray {
        val duration = when (event) {
            SoundEvent.UI_TAP -> 0.10f
            SoundEvent.STONE_SLIDE -> 0.34f
            SoundEvent.BRONZE_ROTATE -> 0.42f
            SoundEvent.WATER_FLOW -> 0.55f
            SoundEvent.UNDO -> 0.22f
            SoundEvent.RESET -> 0.28f
            SoundEvent.HARMONIC -> 0.85f
            SoundEvent.SOLVED -> 1.35f
        }
        val count = (sampleRate * duration).toInt().coerceAtLeast(1)
        val samples = ShortArray(count)
        val random = Random(0x4C554D + event.ordinal * 7919)
        var lowNoise = 0f

        for (i in samples.indices) {
            val t = i.toFloat() / sampleRate
            val white = random.nextFloat() * 2f - 1f
            lowNoise += (white - lowNoise) * 0.06f

            val value = when (event) {
                SoundEvent.UI_TAP ->
                    partial(920f, t, 95f, 0.55f, 1f) +
                        partial(1640f, t, 160f, 0.20f, 1f)

                SoundEvent.STONE_SLIDE -> {
                    val thump = partial(72f, t, 16f, 0.85f, 1f)
                    val scrape = lowNoise * exp((-t * 13f).toDouble()).toFloat() * 1.8f
                    thump + scrape * 0.55f
                }

                SoundEvent.BRONZE_ROTATE -> {
                    var value = partial(430f, t, 14f, 0.46f, 1f) +
                        partial(617f, t, 17f, 0.27f, 1f) +
                        partial(1013f, t, 24f, 0.18f, 1f)
                    if (t < 0.014f) {
                        value += (1f - t / 0.014f) * white * 0.45f
                    }
                    value
                }

                SoundEvent.WATER_FLOW -> {
                    val bubble = sin((2.0 * PI * 286.0 * t).toDouble()).toFloat() *
                        exp((-t * 7f).toDouble()).toFloat()
                    bubble * 0.30f + lowNoise * 0.5f
                }

                SoundEvent.UNDO ->
                    partial(196f, t, 25f, 0.42f, 1f) +
                        partial(392f, t, 42f, 0.16f, 1f)

                SoundEvent.RESET ->
                    partial(64f, t, 18f, 0.62f, 1f) +
                        lowNoise * exp((-t * 20f).toDouble()).toFloat() * 0.7f

                SoundEvent.HARMONIC -> kalimbaChord(
                    t,
                    intArrayOf(0, 2, 3),
                    floatArrayOf(0f, 0.06f, 0.13f),
                    4.0f
                )

                SoundEvent.SOLVED -> kalimbaChord(
                    t,
                    intArrayOf(0, 2, 3, 4, 5),
                    floatArrayOf(0f, 0.05f, 0.10f, 0.16f, 0.24f),
                    3.2f
                )
            }

            val scaled = value.coerceIn(-1f, 1f) * 0.55f * Short.MAX_VALUE
            samples[i] = scaled.toInt().coerceIn(-32768, 32767).toShort()
        }
        return samples
    }

    private fun kalimbaChord(
        t: Float,
        noteIndices: IntArray,
        starts: FloatArray,
        decay: Float
    ): Float {
        var sum = 0f
        for (i in noteIndices.indices) {
            val local = t - starts[i]
            if (local < 0f) continue
            val gain = 0.78f - i * 0.055f
            val frequency = pentatonic[noteIndices[i] % pentatonic.size]
            sum += kalimba(frequency, local, decay) * gain
        }
        return sum * 0.62f
    }

    private fun kalimba(frequency: Float, t: Float, decay: Float): Float {
        return partial(frequency, t, decay, 1.00f, 1.00f) +
            partial(frequency, t, decay, 0.30f, 2.76f) +
            partial(frequency, t, decay, 0.14f, 5.40f)
    }

    private fun partial(
        frequency: Float,
        t: Float,
        decay: Float,
        gain: Float,
        harmonic: Float
    ): Float {
        val phase = (2.0 * PI * frequency * harmonic * t).toDouble()
        val envelope = exp((-decay * harmonic * t).toDouble()).toFloat()
        return sin(phase).toFloat() * envelope * gain
    }

    private class Voice(
        val clip: ShortArray,
        val gain: Float
    ) {
        var position: Int = 0
    }
}
