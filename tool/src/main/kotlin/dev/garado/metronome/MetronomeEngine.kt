package dev.garado.metronome

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import com.thelightphone.sdk.LightVibrator
import com.thelightphone.sdk.SealedLightContext
import com.thelightphone.sdk.ui.LightThemeController
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.locks.LockSupport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private const val SAMPLE_RATE = 44100

/**
 * Drives the metronome's click audio + haptics with sample-accurate timing.
 */
object MetronomeEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r).apply { priority = Thread.MAX_PRIORITY }
    }
    private val hapticsExecutor = Executors.newSingleThreadExecutor()

    private var tickTask: Future<*>? = null
    private var audioTrack: AudioTrack? = null

    private lateinit var vibrator: LightVibrator
    private lateinit var clickSamples: ShortArray
    private lateinit var accentSamples: ShortArray
    private lateinit var subClickSamples: ShortArray

    private var hapticsEnabled = true
    private var accentEnabled = true
    private var isBound = false

    fun bind(lightContext: SealedLightContext, vibrator: LightVibrator) {
        if (isBound) return
        isBound = true

        this.vibrator = vibrator
        clickSamples = loadWavPcm(lightContext, "sounds/click.wav")
        accentSamples = loadWavPcm(lightContext, "sounds/click-accent.wav")
        subClickSamples = loadWavPcm(lightContext, "sounds/click-sub.wav")

        scope.launch {
            combine(
                MetronomeState.isPlaying,
                MetronomeState.bpm,
                MetronomeState.timeSignature,
                MetronomeState.subdivision,
            ) { isPlaying, bpm, timeSignature, subdivision ->
                TickParams(isPlaying, bpm, timeSignature.numerator, subdivision.subdivisionCount)
            }.collectLatest { params ->
                if (params.isPlaying) {
                    start(params.bpm, params.beatsPerMeasure, params.subdivisions)
                } else {
                    stop()
                }
            }
        }

        scope.launch {
            MetronomeState.settings.collectLatest { settings ->
                hapticsEnabled = settings.find { it.label == "Haptic Feedback" }?.enabled ?: true
                accentEnabled = settings.find { it.label == "Downbeat Accent" }?.enabled ?: true

                val invertColors = settings.find { it.label == "Invert Colors" }?.enabled ?: false
                if (invertColors) {
                    LightThemeController.setLightTheme()
                } else {
                    LightThemeController.setDarkTheme()
                }
            }
        }
    }

    private data class TickParams(
        val isPlaying: Boolean,
        val bpm: Int,
        val beatsPerMeasure: Int,
        val subdivisions: Int,
    )

    private val Subdivision.subdivisionCount: Int
        get() = when (this) {
            Subdivision.QUARTER -> 1
            Subdivision.EIGHTH -> 2
            Subdivision.TRIPLET -> 3
            Subdivision.SIXTEENTH -> 4
            Subdivision.QUINTUPLET -> 5
            Subdivision.SEXTUPLET -> 6
        }

    private fun start(bpm: Int, beatsPerMeasure: Int, subdivisions: Int) {
        stop()

        val beatSamples = ((60.0 / bpm) * SAMPLE_RATE).toInt()
        val subSamples = beatSamples / subdivisions

        // add some inaudible audio noise to keep the stream non-silent between clicks.
        // otherwise, bluetooth will go idle in between clicks, and it will lag when waking
        // up for the next click, which sounds super wonky.
        val silence = ShortArray(beatSamples) { i -> (i % 2).toShort() }

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .build()
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val track = AudioTrack(attrs, format, minBuf, AudioTrack.MODE_STREAM, 0)
        audioTrack = track
        track.play()
        track.write(ShortArray(minBuf / 2), 0, minBuf / 2) // prime the pipeline

        var currentBeat = 0
        var writePosition = (minBuf / 2).toLong()
        val timestamp = AudioTimestamp()
        val nsPerFrame = 1_000_000_000L / SAMPLE_RATE

        tickTask = executor.submit {
            while (!Thread.interrupted()) {
                val isAccent = currentBeat == 0 && accentEnabled
                currentBeat = (currentBeat + 1) % beatsPerMeasure

                val beatClick = if (isAccent) accentSamples else clickSamples
                val clickPosition = writePosition
                if (hapticsEnabled && track.getTimestamp(timestamp)) {
                    val clickPresentationNs =
                        timestamp.nanoTime + (clickPosition - timestamp.framePosition) * nsPerFrame
                    hapticsExecutor.submit {
                        val sleepNs = clickPresentationNs - System.nanoTime()
                        if (sleepNs > 0) LockSupport.parkNanos(sleepNs)
                        runCatching { vibrator.click() }
                    }
                }

                val mainLen = minOf(beatClick.size, subSamples)
                track.write(beatClick, 0, mainLen)
                track.write(silence, 0, subSamples - mainLen)
                writePosition += subSamples.toLong()

                for (i in 1 until subdivisions) {
                    val subLen = minOf(subClickSamples.size, subSamples)
                    track.write(subClickSamples, 0, subLen)
                    track.write(silence, 0, subSamples - subLen)
                    writePosition += subSamples.toLong()
                }
            }
        }
    }

    private fun stop() {
        tickTask?.cancel(true)
        tickTask = null
        audioTrack?.stop()
        audioTrack?.release()
        audioTrack = null
    }

    private fun loadWavPcm(lightContext: SealedLightContext, assetPath: String): ShortArray {
        return try {
            val bytes = lightContext.readAsset(assetPath)
            val pcmBytes = bytes.copyOfRange(44, bytes.size) // skip the 44-byte wav header
            val shorts = ShortArray(pcmBytes.size / 2)
            ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
            shorts
        } catch (e: Exception) {
            ShortArray(0)
        }
    }
}
