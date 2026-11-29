package com.choomhub.app.feature.focus

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** The sounds the focus room can play, all made on the phone. */
enum class AmbientKind(val wire: String, val label: String) {
    FireAndRain("fire_rain", "fire + rain"),
    QuietRain("rain", "quiet rain"),
    Waves("waves", "waves"),
    WhiteNoise("white", "white noise"),
    PinkNoise("pink", "pink noise"),
    BrownNoise("brown", "brown noise"),
    ;

    internal fun synth(random: Random, rate: Int = AmbientSound.RATE): Synth = when (this) {
        FireAndRain -> FireAndRain(random, rate)
        QuietRain -> QuietRain(random, rate)
        Waves -> Waves(random, rate)
        WhiteNoise -> WhiteNoise(random)
        PinkNoise -> PinkNoise(random)
        BrownNoise -> BrownNoise(random)
    }

    companion object {
        fun fromWire(wire: String?): AmbientKind? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * The focus room's background sound, made on the phone (no sound files). It's off until you
 * pick one; your pick and the volume are remembered. It plays only while the room is on screen.
 */
@Singleton
class AmbientSound @Inject constructor(@ApplicationContext private val context: Context) {
    private val prefs get() = context.getSharedPreferences("focus_room", Context.MODE_PRIVATE)

    private val _kind = MutableStateFlow(AmbientKind.fromWire(prefs.getString(KEY_KIND, null)))

    /** What's chosen; null for silence. */
    val kind: StateFlow<AmbientKind?> = _kind

    private val _volume = MutableStateFlow(prefs.getFloat(KEY_VOLUME, DEFAULT_VOLUME).coerceIn(0f, 1f))
    val volume: StateFlow<Float> = _volume

    @Volatile private var thread: Thread? = null

    @Volatile private var running = false

    /** Picks a sound (null: silence). It starts at once if [play] is true. */
    fun choose(kind: AmbientKind?, play: Boolean) {
        _kind.value = kind
        prefs.edit { putString(KEY_KIND, kind?.wire) }
        if (kind == null) stop() else if (play) start()
    }

    fun setVolume(v: Float) {
        _volume.value = v.coerceIn(0f, 1f)
        prefs.edit { putFloat(KEY_VOLUME, _volume.value) }
    }

    /** Starts playing if a sound is chosen and it isn't already playing. */
    fun start() {
        if (_kind.value == null || running) return
        running = true
        thread = Thread({ play() }, "focus-ambient").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        thread = null
    }

    private fun play() {
        val size = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(CHUNK * 2)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(size)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: run {
            running = false
            return
        }
        val random = Random(System.nanoTime())
        var playing = _kind.value ?: return
        var synth = playing.synth(random)
        val buffer = ShortArray(CHUNK)
        try {
            track.play()
            var fade = 0f
            var level = _volume.value
            while (running) {
                // Switching sounds: fade the old one out, then the new one in.
                val wanted = _kind.value ?: break
                val target = _volume.value
                for (i in buffer.indices) {
                    if (wanted != playing) {
                        fade = (fade - 1f / (RATE * 0.3f)).coerceAtLeast(0f)
                        if (fade == 0f) {
                            playing = wanted
                            synth = playing.synth(random)
                        }
                    } else {
                        fade = (fade + 1f / (RATE * 2)).coerceAtMost(1f)
                    }
                    level += (target - level) * 0.0005f
                    buffer[i] = (synth.next() * fade * level * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                }
                track.write(buffer, 0, buffer.size)
            }
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    internal companion object {
        const val KEY_KIND = "ambient_kind"
        const val KEY_VOLUME = "ambient_volume"
        const val DEFAULT_VOLUME = 0.6f
        const val RATE = 22_050
        const val CHUNK = 2_048
    }
}

/** A sound, one sample at a time (−1..1). Kept free of Android so it can be tested. */
internal interface Synth {
    fun next(): Float
}

/** Soft filtered noise for the rain with the odd drip, and a low rumble with crackles and pops for the fire. */
internal class FireAndRain(private val random: Random, private val rate: Int = AmbientSound.RATE) : Synth {
    private val rain = QuietRain(random, rate, drips = false)

    // Fire: brown-noise rumble plus decaying crackles.
    private var brown = 0f
    private var crackle = 0f
    private var crackleTone = 0f
    private var crackleFilter = 0f

    private val drip = Drip(random, rate)

    override fun next(): Float {
        val white = random.nextFloat() * 2f - 1f
        brown = (brown + white * 0.02f) * 0.995f
        if (random.nextFloat() < 4f / rate) {
            crackle = 0.4f + random.nextFloat() * 0.6f
            crackleTone = 0.2f + random.nextFloat() * 0.6f
        }
        crackleFilter += crackleTone * (white - crackleFilter)
        val pop = crackleFilter * crackle
        crackle *= exp(-1f / (rate * 0.012f))
        return (rain.next() * 0.32f + brown * 1.6f + pop * 0.5f + drip.next() * 0.4f).coerceIn(-1f, 1f)
    }
}

/** Rain on its own: white noise low-passed into a hiss, with a slow swell (and drips, unless asked not to). */
internal class QuietRain(private val random: Random, private val rate: Int = AmbientSound.RATE, drips: Boolean = true) : Synth {
    private var low = 0f
    private var swell = 0.0
    private val drip = if (drips) Drip(random, rate) else null

    override fun next(): Float {
        val white = random.nextFloat() * 2f - 1f
        low += 0.18f * (white - low)
        swell += 2 * PI * 0.07 / rate
        val rain = low * (0.55f + 0.12f * sin(swell).toFloat())
        return (rain + (drip?.next() ?: 0f) * 0.15f).coerceIn(-1f, 1f)
    }
}

/** A drip now and then: a short falling tone. */
private class Drip(private val random: Random, private val rate: Int) {
    private var level = 0f
    private var phase = 0.0
    private var freq = 0.0

    fun next(): Float {
        if (random.nextFloat() < 0.6f / rate) {
            level = 0.25f
            phase = 0.0
            freq = 900.0 + random.nextDouble() * 900.0
        }
        phase += 2 * PI * freq / rate
        freq *= 0.9995
        val out = (sin(phase) * level).toFloat()
        level *= exp(-1f / (rate * 0.03f))
        return out
    }
}

/** Waves rolling in every ten seconds or so: low noise that swells and draws back, a little different each time. */
internal class Waves(private val random: Random, private val rate: Int = AmbientSound.RATE) : Synth {
    private var low = 0f
    private var lower = 0f
    private var t = 0.0
    private var length = nextLength()

    private fun nextLength() = 7.0 + random.nextDouble() * 6.0

    override fun next(): Float {
        val white = random.nextFloat() * 2f - 1f
        t += 1.0 / rate
        if (t >= length) {
            t -= length
            length = nextLength()
        }
        // Quick rise as the wave breaks, then a long wash back out.
        val p = t / length
        val swell = if (p < 0.25) sin(p / 0.25 * PI / 2) else exp(-(p - 0.25) * 4.5)
        val bright = (0.03 + 0.25 * swell).toFloat()
        low += bright * (white - low)
        lower += 0.02f * (white - lower)
        return (low * (0.15f + 0.7f * swell.toFloat()) + lower * 0.9f).coerceIn(-1f, 1f)
    }
}

internal class WhiteNoise(private val random: Random) : Synth {
    override fun next(): Float = (random.nextFloat() * 2f - 1f) * 0.25f
}

/** Pink noise (equal energy per octave), by Paul Kellet's filter. */
internal class PinkNoise(private val random: Random) : Synth {
    private var b0 = 0f
    private var b1 = 0f
    private var b2 = 0f

    override fun next(): Float {
        val white = random.nextFloat() * 2f - 1f
        b0 = 0.99765f * b0 + white * 0.0990460f
        b1 = 0.96300f * b1 + white * 0.2965164f
        b2 = 0.57000f * b2 + white * 1.0526913f
        return ((b0 + b1 + b2 + white * 0.1848f) * 0.12f).coerceIn(-1f, 1f)
    }
}

/** Brown noise: a deep rumble (white noise added up, with a slow leak back to the middle). */
internal class BrownNoise(private val random: Random) : Synth {
    private var level = 0f

    override fun next(): Float {
        level = (level + (random.nextFloat() * 2f - 1f) * 0.02f) * 0.996f
        return (level * 2.2f).coerceIn(-1f, 1f)
    }
}
