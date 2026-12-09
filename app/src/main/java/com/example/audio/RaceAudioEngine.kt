package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import com.example.engine.RaceStatus
import com.example.engine.RaceTelemetry
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class RaceAudioEngine {

    @Volatile
    private var running: Boolean = false

    @Volatile
    private var active: Boolean = false

    @Volatile
    private var muted: Boolean = false

    @Volatile
    private var targetRpm: Float = 0.14f

    @Volatile
    private var targetSpeedKmh: Int = 0

    @Volatile
    private var nitroActive: Boolean = false

    @Volatile
    private var screechIntensity: Float = 0f

    @Volatile
    private var crashBurstGain: Float = 0f

    @Volatile
    private var nearMissChimeGain: Float = 0f

    @Volatile
    private var finishChimeGain: Float = 0f

    private var lastWallHits = 0
    private var lastCarHits = 0
    private var lastNearMisses = 0
    private var lastStatus = RaceStatus.READY
    private var audioThread: Thread? = null

    fun start() {
        if (running) return
        running = true
        audioThread = thread(start = true, isDaemon = true, name = "VelocityXAudio") {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            } catch (_: Throwable) {
            }
            runAudioLoop()
        }
    }

    fun setActive(isActive: Boolean) {
        active = isActive
    }

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
    }

    fun updateFromTelemetry(telemetry: RaceTelemetry, steerMagnitude: Float) {
        if (telemetry.status == RaceStatus.READY && telemetry.elapsedMs == 0L) {
            lastWallHits = 0
            lastCarHits = 0
            lastNearMisses = 0
        }

        if (telemetry.carHits > lastCarHits || telemetry.wallHits > lastWallHits) {
            crashBurstGain = if (telemetry.carHits > lastCarHits) 1.0f else 0.72f
        }
        lastCarHits = telemetry.carHits
        lastWallHits = telemetry.wallHits

        if (telemetry.nearMisses > lastNearMisses) {
            nearMissChimeGain = 0.85f
        }
        lastNearMisses = telemetry.nearMisses

        if (lastStatus != RaceStatus.FINISHED && telemetry.status == RaceStatus.FINISHED) {
            finishChimeGain = 1.0f
        }
        lastStatus = telemetry.status

        targetRpm = if (telemetry.status == RaceStatus.PAUSED) 0.08f else telemetry.rpmNormalized
        targetSpeedKmh = telemetry.speedKmh
        nitroActive = telemetry.isNitroActive && telemetry.status == RaceStatus.RACING

        val hardTurn = steerMagnitude > 0.55f && telemetry.speedKmh > 68
        val hardBrake = telemetry.isBraking && telemetry.speedKmh > 75
        screechIntensity = when {
            telemetry.status != RaceStatus.RACING -> 0f
            hardTurn || hardBrake -> ((telemetry.speedKmh - 55f) / 160f).coerceIn(0.25f, 0.9f)
            else -> 0f
        }
    }

    fun release() {
        running = false
        active = false
        try {
            audioThread?.join(250L)
        } catch (_: InterruptedException) {
        }
        audioThread = null
    }

    private fun runAudioLoop() {
        val sampleRate = 22050
        val chunkSamples = 512
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufBytes <= 0) return

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minBufBytes, chunkSamples * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            return
        }

        val buffer = ShortArray(chunkSamples)
        var phaseMain = 0.0
        var phaseSub = 0.0
        var phaseTurbo = 0.0
        var phaseChime = 0.0
        var smoothRpm = 0.14f
        var noiseSeed = 0x13579BDF

        try {
            track.play()
            while (running) {
                if (!active || muted) {
                    buffer.fill(0)
                    track.write(buffer, 0, buffer.size)
                    Thread.sleep(25L)
                    continue
                }

                smoothRpm += (targetRpm - smoothRpm) * 0.15f
                val baseFreq = 42.0 + smoothRpm * 145.0 + (if (nitroActive) 22.0 else 0.0)
                val turboFreq = 320.0 + smoothRpm * 620.0

                val crashLocal = crashBurstGain
                val screechLocal = screechIntensity
                val nearMissLocal = nearMissChimeGain
                val finishLocal = finishChimeGain

                crashBurstGain *= 0.86f
                if (crashBurstGain < 0.01f) crashBurstGain = 0f
                nearMissChimeGain *= 0.88f
                if (nearMissChimeGain < 0.01f) nearMissChimeGain = 0f
                finishChimeGain *= 0.94f
                if (finishChimeGain < 0.01f) finishChimeGain = 0f

                for (i in 0 until chunkSamples) {
                    phaseMain += 2.0 * PI * baseFreq / sampleRate
                    phaseSub += 2.0 * PI * (baseFreq * 0.5) / sampleRate
                    phaseTurbo += 2.0 * PI * turboFreq / sampleRate
                    phaseChime += 2.0 * PI * 660.0 / sampleRate

                    if (phaseMain > 2.0 * PI) phaseMain -= 2.0 * PI
                    if (phaseSub > 2.0 * PI) phaseSub -= 2.0 * PI
                    if (phaseTurbo > 2.0 * PI) phaseTurbo -= 2.0 * PI
                    if (phaseChime > 2.0 * PI) phaseChime -= 2.0 * PI

                    // Fast LCG pseudo-noise for exhaust crackle, screech, and crash crunch
                    noiseSeed = noiseSeed * 1664525 + 1013904223
                    val white = ((noiseSeed shr 16) and 0xFFFF) / 32768.0 - 1.0

                    // Engine harmonics (deep V8/V12 rumble + mid-range roar)
                    val engineWave =
                        0.45 * sin(phaseMain) +
                        0.28 * sin(phaseMain * 2.0) +
                        0.15 * sin(phaseMain * 3.0) +
                        0.26 * sin(phaseSub)

                    val engineGain = 0.14 + (targetSpeedKmh / 320.0).coerceIn(0.0, 0.22)
                    var sample = engineWave * engineGain

                    // Turbo / NOS jet roar
                    if (nitroActive) {
                        sample += (0.12 * sin(phaseTurbo) + 0.16 * white)
                    }

                    // Tire screech
                    if (screechLocal > 0.05f) {
                        val squeal = sin(phaseTurbo * 2.4) * 0.55 + white * 0.45
                        sample += squeal * screechLocal * 0.16
                    }

                    // Crash impact crunch & low-end boom
                    if (crashLocal > 0.02f) {
                        val boom = sin(phaseSub * 0.65) * 0.55 + white * 0.75
                        sample += boom * crashLocal * 0.45
                    }

                    // Near-miss whoosh & finish fanfare chord
                    if (nearMissLocal > 0.02f) {
                        sample += sin(phaseChime * 1.25) * nearMissLocal * 0.18
                    }
                    if (finishLocal > 0.02f) {
                        val chord = sin(phaseChime) + 0.7 * sin(phaseChime * 1.25) + 0.6 * sin(phaseChime * 1.5)
                        sample += chord * finishLocal * 0.14
                    }

                    val clamped = (sample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt()
                    buffer[i] = clamped.toShort()
                }

                track.write(buffer, 0, buffer.size)
            }
        } catch (_: Throwable) {
        } finally {
            try {
                track.stop()
                track.release()
            } catch (_: Throwable) {
            }
        }
    }
}
