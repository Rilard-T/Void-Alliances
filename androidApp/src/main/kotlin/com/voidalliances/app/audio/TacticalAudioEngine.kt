package com.voidalliances.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import com.voidalliances.app.render.PlanetLightSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Набор процедурных тактических звуков интерфейса Void Alliances: Starlight.
 * Все буферы короткие (45–180 мс), 16-bit mono PCM, с плавным fade-in/fade-out без щелчков.
 */
enum class TacticalSound(val durationMs: Int) {
    /** Сухой короткий тактический импульс нажатия UI. */
    UI_TAP(48),

    /** Мягкий двухтональный sci-fi свип вверх при открытии модального окна. */
    MODAL_OPEN(120),

    /** Мягкий двухтональный sci-fi свип вниз при закрытии модального окна. */
    MODAL_CLOSE(110),

    /** Глубокий подтверждающий аккорд для запуска стройки, верфи или исследования. */
    BUILD_START(165),

    /** Низкочастотный нарастающий гул при отправке флота / варпе. */
    WARP_ENGAGE(180),

    /** Сдержанный двухтактный сигнал уведомления, налёта или боевого отчёта. */
    ALERT_PING(140),
}

/**
 * Лёгкий процедурный звуковой движок на базе `AudioTrack` (`MODE_STATIC`).
 *
 * - Никаких внешних аудио-файлов и декодеров: PCM-буферы генерируются детерминированно
 *   в памяти один раз при старте (~32 КБ RAM на все 6 звуков).
 * - Плавная огибающая `fade-in / fade-out` (косинусное окно) исключает щелчки на границах.
 * - Безопасен для потоков, не перехватывает AudioFocus и не падает на эмуляторах/устройствах
 *   без активного аудиовыхода.
 */
object TacticalAudioEngine {

    private const val SAMPLE_RATE = 22_050
    private const val MIN_RETRIGGER_MS = 28L
    private const val MASTER_GAIN = 0.28

    private val lock = Any()
    private val pcmCache = HashMap<TacticalSound, ShortArray>(TacticalSound.entries.size)
    private val tracks = HashMap<TacticalSound, AudioTrack>(TacticalSound.entries.size)
    private val lastPlayedMs = HashMap<TacticalSound, Long>(TacticalSound.entries.size)

    @Volatile
    private var initialized = false

    /** Предгенерация всех PCM-буферов и прогрев статических `AudioTrack`. */
    fun initialize() {
        synchronized(lock) {
            if (initialized && tracks.isNotEmpty()) return
            TacticalSound.entries.forEach { sound ->
                val pcm = pcmCache.getOrPut(sound) { synthesize(sound) }
                if (!tracks.containsKey(sound)) {
                    buildStaticTrack(pcm)?.let { tracks[sound] = it }
                }
            }
            initialized = true
        }
    }

    /** Воспроизвести тактический звук, если в настройках включены «Тактические звуки UI». */
    fun play(sound: TacticalSound) {
        if (!PlanetLightSettings.soundEnabled) return
        val now = runCatching { SystemClock.elapsedRealtime() }.getOrDefault(0L)
        synchronized(lock) {
            val prev = lastPlayedMs[sound] ?: 0L
            if (now > 0L && now - prev < MIN_RETRIGGER_MS) return
            lastPlayedMs[sound] = now

            val pcm = pcmCache.getOrPut(sound) { synthesize(sound) }
            val existing = tracks[sound]
            val track = if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) {
                existing
            } else {
                existing?.let { runCatching { it.release() } }
                buildStaticTrack(pcm)?.also { tracks[sound] = it }
            } ?: return

            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                } else if (track.playState != AudioTrack.PLAYSTATE_STOPPED) {
                    track.stop()
                }
                track.reloadStaticData()
                track.play()
            }
        }
    }

    /** Безопасное освобождение всех `AudioTrack` при уничтожении `Activity`. */
    fun release() {
        synchronized(lock) {
            tracks.values.forEach { track ->
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.stop()
                    }
                    track.release()
                }
            }
            tracks.clear()
            lastPlayedMs.clear()
            initialized = false
        }
    }

    private fun buildStaticTrack(pcm: ShortArray): AudioTrack? = runCatching {
        val byteSize = pcm.size * 2
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(byteSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return null
        }
        val written = track.write(pcm, 0, pcm.size)
        if (written <= 0) {
            track.release()
            return null
        }
        track
    }.getOrNull()

    /** Детерминированный синтез 16-bit mono PCM-буфера для указанного тактического события. */
    internal fun synthesize(sound: TacticalSound): ShortArray {
        val sampleCount = ((SAMPLE_RATE * sound.durationMs) / 1000).coerceAtLeast(1)
        val out = ShortArray(sampleCount)
        val durationSec = sampleCount.toDouble() / SAMPLE_RATE

        // Косинусный fade-in и fade-out убирают щелчки на стыках буфера.
        val fadeInSamples = ((SAMPLE_RATE * 5) / 1000).coerceAtMost(sampleCount / 4).coerceAtLeast(1)
        val fadeOutSamples = ((SAMPLE_RATE * 22) / 1000).coerceAtMost(sampleCount / 2).coerceAtLeast(1)

        var phaseA = 0.0
        var phaseB = 0.0
        var phaseC = 0.0

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / SAMPLE_RATE
            val u = i.toDouble() / sampleCount.toDouble() // 0..1

            val rawSample = when (sound) {
                TacticalSound.UI_TAP -> {
                    // Короткий сухой тактический импульс: быстрый спад частоты и экспоненциальное затухание.
                    val freq = 1_120.0 - 540.0 * u
                    phaseA += 2.0 * PI * freq / SAMPLE_RATE
                    phaseB += 2.0 * PI * (freq * 1.98) / SAMPLE_RATE
                    val decay = exp(-t * 68.0)
                    (0.76 * sin(phaseA) + 0.24 * sin(phaseB)) * decay
                }

                TacticalSound.MODAL_OPEN -> {
                    // Мягкий двухтональный свип вверх: 410 -> 680 Гц + тонкая квинта.
                    val f1 = 410.0 + 270.0 * (u * u * (3.0 - 2.0 * u))
                    val f2 = if (u < 0.45) 615.0 else 820.0 + 120.0 * ((u - 0.45) / 0.55)
                    phaseA += 2.0 * PI * f1 / SAMPLE_RATE
                    phaseB += 2.0 * PI * f2 / SAMPLE_RATE
                    val env = sin(PI * u) * (0.82 + 0.18 * exp(-t * 8.0))
                    (0.68 * sin(phaseA) + 0.32 * sin(phaseB)) * env
                }

                TacticalSound.MODAL_CLOSE -> {
                    // Мягкий двухтональный свип вниз: 640 -> 340 Гц.
                    val smooth = u * u * (3.0 - 2.0 * u)
                    val f1 = 640.0 - 300.0 * smooth
                    val f2 = 960.0 - 440.0 * smooth
                    phaseA += 2.0 * PI * f1 / SAMPLE_RATE
                    phaseB += 2.0 * PI * f2 / SAMPLE_RATE
                    val env = sin(PI * u) * exp(-t * 4.5)
                    (0.72 * sin(phaseA) + 0.28 * sin(phaseB)) * env
                }

                TacticalSound.BUILD_START -> {
                    // Глубокий подтверждающий аккорд: корень 220 Гц + квинта 330 Гц + октава 440 Гц.
                    phaseA += 2.0 * PI * 220.0 / SAMPLE_RATE
                    phaseB += 2.0 * PI * 330.0 / SAMPLE_RATE
                    phaseC += 2.0 * PI * 440.0 / SAMPLE_RATE
                    val secondTone = if (u > 0.24) ((u - 0.24) / 0.76).coerceIn(0.0, 1.0) else 0.0
                    val env = exp(-t * 9.5) * (0.85 + 0.15 * sin(PI * u))
                    (0.48 * sin(phaseA) + 0.30 * sin(phaseB) * (0.4 + 0.6 * secondTone) + 0.22 * sin(phaseC) * secondTone) * env
                }

                TacticalSound.WARP_ENGAGE -> {
                    // Низкочастотный нарастающий гул варп-двигателя: 82 -> 240 Гц с субгармоникой.
                    val rise = u * u
                    val f1 = 82.0 + 158.0 * rise
                    val f2 = f1 * 2.0
                    val fSub = 48.0 + 42.0 * u
                    phaseA += 2.0 * PI * f1 / SAMPLE_RATE
                    phaseB += 2.0 * PI * f2 / SAMPLE_RATE
                    phaseC += 2.0 * PI * fSub / SAMPLE_RATE
                    val swell = sin(PI * u.coerceIn(0.0, 1.0)) * (0.45 + 0.55 * u)
                    (0.52 * sin(phaseA) + 0.26 * sin(phaseB) + 0.22 * sin(phaseC)) * swell
                }

                TacticalSound.ALERT_PING -> {
                    // Сдержанный тактический двухтактный сигнал уведомления/боя (880 Гц -> 1046.5 Гц).
                    val freq = if (t < durationSec * 0.48) 880.0 else 1_046.5
                    phaseA += 2.0 * PI * freq / SAMPLE_RATE
                    phaseB += 2.0 * PI * (freq * 1.5) / SAMPLE_RATE
                    val pulseT = if (t < durationSec * 0.48) t else (t - durationSec * 0.48)
                    val pulseEnv = exp(-pulseT * 28.0)
                    (0.80 * sin(phaseA) + 0.20 * sin(phaseB)) * pulseEnv
                }
            }

            // Гладкая огибающая на входе и выходе (100% без щелчков).
            val edgeEnv = when {
                i < fadeInSamples -> 0.5 * (1.0 - cos(PI * i.toDouble() / fadeInSamples))
                i >= sampleCount - fadeOutSamples -> {
                    val rem = (sampleCount - 1 - i).coerceAtLeast(0)
                    0.5 * (1.0 - cos(PI * rem.toDouble() / fadeOutSamples))
                }
                else -> 1.0
            }

            val scaled = (rawSample * edgeEnv * MASTER_GAIN).coerceIn(-1.0, 1.0)
            out[i] = (scaled * Short.MAX_VALUE).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        // Гарантируем ровно нулевые конечные отсчёты (никакого DC-ступеньки при остановке AudioTrack).
        out[0] = 0
        out[sampleCount - 1] = 0
        return out
    }
}
