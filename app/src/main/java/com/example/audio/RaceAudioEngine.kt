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
import kotlin.math.ceil
import kotlin.math.sin

/**
 * Fully synthesised racing audio (no asset files):
 *  - V8-style engine from firing-frequency harmonics with cylinder burble, load-dependent growl and a
 *    rev limiter bounce
 *  - turbo spool whistle with blow-off valve on throttle lift, gear-shift pops and exhaust crackle
 *  - tyre squeal driven by the physics tyre-slip value, wind noise that rises with speed
 *  - NOS roar, crash impacts, near-miss whoosh, countdown beeps and finish fanfare
 */
class RaceAudioEngine {

    @Volatile private var running: Boolean = false
    @Volatile private var active: Boolean = false
    @Volatile private var muted: Boolean = false

    @Volatile private var targetRpm: Float = 0.14f
    @Volatile private var targetThrottle: Float = 0f
    @Volatile private var targetSpeedKmh: Int = 0
    @Volatile private var nitroActive: Boolean = false
    @Volatile private var tireSlip: Float = 0f
    @Volatile private var revLimiter: Boolean = false
    @Volatile private var scraping: Boolean = false
    @Volatile private var paused: Boolean = false

    // one-shot event requests, consumed by the audio thread
    @Volatile private var crashBurstGain: Float = 0f
    @Volatile private var nearMissGain: Float = 0f
    @Volatile private var finishChimeGain: Float = 0f
    @Volatile private var shiftPopGain: Float = 0f
    @Volatile private var coinChimeGain: Float = 0f
    @Volatile private var pendingBeepCode: Int = 0 // 0=none, 1=countdown tick, 2=GO long beep

    private var lastWallHits = 0
    private var lastCarHits = 0
    private var lastNearMisses = 0
    private var lastShiftCounter = 0
    private var lastCoinsCollected = 0
    private var lastStatus = RaceStatus.READY
    private var lastCountdownCeil = 0
    private var lastShowGo = false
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
        val enteringFreshReady = (lastStatus != RaceStatus.READY && telemetry.status == RaceStatus.READY) ||
            (telemetry.status == RaceStatus.READY && telemetry.elapsedMs == 0L && telemetry.countdownSec == 0f)
        if (enteringFreshReady) {
            lastWallHits = 0
            lastCarHits = 0
            lastNearMisses = 0
            lastShiftCounter = telemetry.gearShiftCounter
            lastCoinsCollected = 0
            lastCountdownCeil = 0
            lastShowGo = false
        }

        if (telemetry.carHits > lastCarHits || telemetry.wallHits > lastWallHits) {
            crashBurstGain = if (telemetry.carHits > lastCarHits) 1.0f else 0.72f
        }
        lastCarHits = telemetry.carHits
        lastWallHits = telemetry.wallHits

        if (telemetry.nearMisses > lastNearMisses) nearMissGain = 0.85f
        lastNearMisses = telemetry.nearMisses

        if (telemetry.coinsCollected > lastCoinsCollected) coinChimeGain = 1.0f
        lastCoinsCollected = telemetry.coinsCollected

        if (telemetry.gearShiftCounter != lastShiftCounter) {
            if (telemetry.throttleNormalized > 0.4f) shiftPopGain = 0.55f
            lastShiftCounter = telemetry.gearShiftCounter
        }

        if (lastStatus != RaceStatus.FINISHED && telemetry.status == RaceStatus.FINISHED) {
            finishChimeGain = 1.0f
        }
        lastStatus = telemetry.status

        // Grid countdown beeps: 3-2-1 low, GO high
        val cd = if (telemetry.countdownSec > 0f) ceil(telemetry.countdownSec).toInt() else 0
        if (cd != lastCountdownCeil && cd in 1..3) pendingBeepCode = BEEP_COUNTDOWN
        lastCountdownCeil = cd
        if (telemetry.showGo && !lastShowGo) {
            pendingBeepCode = BEEP_GO
        }
        lastShowGo = telemetry.showGo

        paused = telemetry.status == RaceStatus.PAUSED
        targetRpm = if (paused) 0.08f else telemetry.rpmNormalized
        targetThrottle = if (paused) 0f else telemetry.throttleNormalized
        targetSpeedKmh = telemetry.speedKmh
        nitroActive = telemetry.isNitroActive && telemetry.status == RaceStatus.RACING
        revLimiter = telemetry.isRevLimiter
        scraping = telemetry.isScraping && telemetry.speedKmh > 20
        tireSlip = if (telemetry.status == RaceStatus.RACING) telemetry.tireSlip else 0f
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
        val sampleRate = 44100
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
                .setBufferSizeInBytes(maxOf(minBufBytes, chunkSamples * 2 * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            return
        }

        val twoPi = 2.0 * PI
        val buffer = ShortArray(chunkSamples)

        var firePhase = 0.0
        var turboPhase = 0.0
        var squealPhase = 0.0
        var whinePhase = 0.0
        var beepPhase = 0.0
        var chimePhase = 0.0
        var sweepPhase = 0.0

        var rpm = 0.14
        var throttle = 0.0
        var boost = 0.0
        var windLevel = 0.0
        var nitroLevel = 0.0
        var squealLevel = 0.0
        var lowNoise = 0.0
        var windNoise = 0.0
        var hpPrev = 0.0
        var hpOut = 0.0
        var rumbleNoise = 0.0
        var noiseSeed = 0x13579BDF

        var bovGain = 0.0
        var popGain = 0.0
        var crashGain = 0.0
        var missGain = 0.0
        var coinGain = 0.0
        var coinPhase = 0.0
        var finishGain = 0.0
        var beepSamplesLeft = 0
        var beepTotal = 1
        var beepHz = 0.0
        var prevThrottleTarget = 0.0
        var limiterPhase = 0.0
        var crackle = 0.0
        var sampleCounter = 0L

        var isPlaying = false
        try {
            while (running) {
                if (!active || muted) {
                    crashBurstGain = 0f
                    nearMissGain = 0f
                    finishChimeGain = 0f
                    shiftPopGain = 0f
                    coinChimeGain = 0f
                    pendingBeepCode = BEEP_NONE
                    bovGain = 0.0
                    popGain = 0.0
                    crashGain = 0.0
                    missGain = 0.0
                    coinGain = 0.0
                    finishGain = 0.0
                    crackle = 0.0
                    beepSamplesLeft = 0
                    if (isPlaying) {
                        track.pause()
                        track.flush()
                        isPlaying = false
                    }
                    Thread.sleep(30L)
                    continue
                }
                if (!isPlaying) {
                    track.play()
                    isPlaying = true
                }

                // Consume one-shot requests
                if (crashBurstGain > 0f) { crashGain = crashBurstGain.toDouble(); crashBurstGain = 0f }
                if (nearMissGain > 0f) { missGain = nearMissGain.toDouble(); nearMissGain = 0f }
                if (finishChimeGain > 0f) { finishGain = finishChimeGain.toDouble(); finishChimeGain = 0f }
                if (shiftPopGain > 0f) { popGain = shiftPopGain.toDouble(); shiftPopGain = 0f }
                if (coinChimeGain > 0f) { coinGain = coinChimeGain.toDouble(); coinPhase = 0.0; coinChimeGain = 0f }
                val beepCode = pendingBeepCode
                if (beepCode != BEEP_NONE) {
                    pendingBeepCode = BEEP_NONE
                    beepHz = if (beepCode == BEEP_GO) 880.0 else 440.0
                    beepTotal = if (beepCode == BEEP_GO) (sampleRate * 0.45).toInt() else (sampleRate * 0.14).toInt()
                    beepSamplesLeft = beepTotal
                }

                val rpmTarget = targetRpm.toDouble()
                val throttleTarget = targetThrottle.toDouble()
                val speedNorm = (targetSpeedKmh / 300.0).coerceIn(0.0, 1.2)
                val slipTarget = tireSlip.toDouble()
                val nitroTarget = if (nitroActive) 1.0 else 0.0
                val limiter = revLimiter
                val scrape = scraping

                // Blow-off valve when the driver lifts off at high boost
                if (prevThrottleTarget > 0.6 && throttleTarget < 0.25 && rpm > 0.45) {
                    bovGain = 0.55
                    crackle = 0.9
                }
                prevThrottleTarget = throttleTarget

                for (i in 0 until chunkSamples) {
                    sampleCounter++

                    // control-rate smoothing per sample
                    rpm += (rpmTarget - rpm) * 0.0011
                    throttle += (throttleTarget - throttle) * 0.0018
                    boost += ((throttle * rpm * rpm) - boost) * (if (throttle * rpm * rpm > boost) 0.00035 else 0.0009)
                    windLevel += (speedNorm * speedNorm - windLevel) * 0.0006
                    nitroLevel += (nitroTarget - nitroLevel) * 0.0012
                    squealLevel += (slipTarget - squealLevel) * (if (slipTarget > squealLevel) 0.0030 else 0.0012)

                    noiseSeed = noiseSeed * 1664525 + 1013904223
                    val white = ((noiseSeed shr 16) and 0xFFFF) / 32768.0 - 1.0
                    lowNoise += (white - lowNoise) * 0.10
                    windNoise += (white - windNoise) * 0.035
                    rumbleNoise += (white - rumbleNoise) * 0.012
                    hpOut = 0.92 * (hpOut + white - hpPrev)
                    hpPrev = white

                    // ---------------- engine ----------------
                    val crankRpm = 900.0 + rpm * 7300.0
                    val fireHz = crankRpm / 60.0 * 4.0 // V8: 4 firing events per crank revolution
                    firePhase += twoPi * fireHz / sampleRate
                    if (firePhase > twoPi * 64.0) firePhase -= twoPi * 64.0

                    val load = 0.30 + 0.70 * throttle
                    val burble = 0.80 + 0.20 * sin(firePhase * 0.25) // cylinder imbalance
                    var engine =
                        sin(firePhase) * 0.50 +
                        sin(firePhase * 2.0 + 0.6) * 0.34 * (0.5 + load) +
                        sin(firePhase * 3.0 + 1.1) * 0.22 * load +
                        sin(firePhase * 4.0 + 0.2) * 0.14 +
                        sin(firePhase * 6.0 + 2.0) * 0.10 * load +
                        sin(firePhase * 0.5) * 0.30
                    engine *= burble
                    // bounce the level when sitting on the limiter
                    if (limiter) {
                        limiterPhase += twoPi * 17.0 / sampleRate
                        engine *= if (sin(limiterPhase) > 0.2) 1.0 else 0.25
                    }
                    var sample = engine * (0.10 + 0.15 * load)

                    // intake / exhaust roar
                    sample += lowNoise * (0.03 + 0.10 * throttle) * (0.4 + rpm)
                    // gear whine
                    whinePhase += twoPi * (500.0 + rpm * 2200.0) / sampleRate
                    sample += sin(whinePhase) * 0.012 * speedNorm

                    // turbo whistle
                    turboPhase += twoPi * (1500.0 + boost * 6200.0) / sampleRate
                    sample += sin(turboPhase) * boost * 0.07
                    // blow-off valve + exhaust crackle on lift
                    if (bovGain > 0.01) {
                        sample += hpOut * bovGain * 0.20
                        bovGain *= 0.99991
                    }
                    if (crackle > 0.02) {
                        if ((noiseSeed ushr 20) % 2200 == 0) sample += white * 0.55 * crackle
                        crackle *= 0.99995
                    }
                    // shift pop
                    if (popGain > 0.01) {
                        sample += (white * 0.25 + sin(sampleCounter * 0.011) * 0.30) * popGain
                        popGain *= 0.9990
                    }

                    // wind + road rumble
                    sample += windNoise * windLevel * 0.55
                    sample += rumbleNoise * speedNorm * 0.20

                    // NOS roar
                    if (nitroLevel > 0.01) {
                        sample += (hpOut * 0.5 + lowNoise * 0.6) * nitroLevel * 0.13
                        sample += sin(turboPhase * 0.5) * nitroLevel * 0.03
                    }

                    // tyre squeal (frequency-modulated tone + grit)
                    if (squealLevel > 0.03) {
                        squealPhase += twoPi * (760.0 + squealLevel * 520.0 + speedNorm * 160.0) / sampleRate
                        val squeal = sin(squealPhase + lowNoise * 4.0) * 0.6 + hpOut * 0.4
                        sample += squeal * squealLevel * 0.12
                    }

                    // wall scrape
                    if (scrape) {
                        sample += hpOut * 0.12 + lowNoise * 0.08
                    }

                    // collisions
                    if (crashGain > 0.02) {
                        sample += (lowNoise * 1.2 + white * 0.5 + sin(sampleCounter * 0.0045) * 0.8) * crashGain * 0.35
                        crashGain *= 0.99985
                    }

                    // near-miss whoosh (falling sweep)
                    if (missGain > 0.02) {
                        sweepPhase += twoPi * (300.0 + missGain * 1300.0) / sampleRate
                        sample += (sin(sweepPhase) * 0.4 + windNoise * 0.9) * missGain * 0.16
                        missGain *= 0.99965
                    }

                    // countdown beeps
                    if (beepSamplesLeft > 0) {
                        beepPhase += twoPi * beepHz / sampleRate
                        val env = (beepSamplesLeft.toDouble() / beepTotal).coerceIn(0.0, 1.0)
                        sample += sin(beepPhase) * 0.22 * minOf(1.0, env * 6.0)
                        beepSamplesLeft--
                    }

                    // gold coin pickup chime (two-step sparkling arpeggio)
                    if (coinGain > 0.02) {
                        val freq = if (coinGain > 0.48) 1046.5 else 1396.9
                        coinPhase += twoPi * freq / sampleRate
                        sample += (sin(coinPhase) * 0.65 + sin(coinPhase * 2.0) * 0.25) * coinGain * 0.22
                        coinGain *= 0.99945
                    }

                    // finish fanfare
                    if (finishGain > 0.02) {
                        chimePhase += twoPi * 660.0 / sampleRate
                        val chord = sin(chimePhase) + 0.7 * sin(chimePhase * 1.25) + 0.6 * sin(chimePhase * 1.5)
                        sample += chord * finishGain * 0.12
                        finishGain *= 0.99993
                    }

                    // gentle soft-clip so loud overlaps never harshly distort
                    val clipped = sample / (1.0 + abs(sample) * 0.9)
                    buffer[i] = (clipped.coerceIn(-0.97, 0.97) * Short.MAX_VALUE).toInt().toShort()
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

    private companion object {
        const val BEEP_NONE = 0
        const val BEEP_COUNTDOWN = 1
        const val BEEP_GO = 2
    }
}
