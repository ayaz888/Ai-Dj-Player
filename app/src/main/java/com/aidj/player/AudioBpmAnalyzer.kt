package com.aidj.player

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

/**
 * Estimates tempo from decoded PCM audio. This is a practical beat-period estimate,
 * not musical key/style recognition or phase-accurate beat matching.
 */
object AudioBpmAnalyzer {
    suspend fun analyze(context: Context, uri: Uri): Int? = withContext(Dispatchers.IO) {
        runCatching { decodeAndEstimate(context, uri) }.getOrNull()
    }

    private fun decodeAndEstimate(context: Context, uri: Uri): Int? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    format = candidate
                    break
                }
            }
            val audioFormat = format ?: return null
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(audioFormat, null, null, 0)
            decoder.start()

            val info = MediaCodec.BufferInfo()
            val envelope = ArrayList<Double>(18000)
            var inputDone = false
            var outputDone = false
            var channels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            val samplesPerWindow = max(1, sampleRate / 100) // 10 ms
            var sum = 0.0
            var count = 0

            while (!outputDone && envelope.size < 18000) {
                if (!inputDone) {
                    val inputIndex = decoder.dequeueInputBuffer(10000)
                    if (inputIndex >= 0) {
                        val input = decoder.getInputBuffer(inputIndex) ?: continue
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = decoder.dequeueOutputBuffer(info, 10000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = decoder.outputFormat
                        if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                            channels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outputIndex >= 0) {
                        val output = decoder.getOutputBuffer(outputIndex)
                        if (output != null && info.size > 0) {
                            output.position(info.offset)
                            output.limit(info.offset + info.size)
                            val pcm = output.slice().order(java.nio.ByteOrder.LITTLE_ENDIAN)
                            while (pcm.remaining() >= 2 * channels) {
                                var frameEnergy = 0.0
                                repeat(channels) {
                                    val sample = pcm.short.toInt() / 32768.0
                                    frameEnergy += sample * sample
                                }
                                sum += frameEnergy / channels
                                count++
                                if (count >= samplesPerWindow) {
                                    envelope.add(kotlin.math.sqrt(sum / count))
                                    sum = 0.0
                                    count = 0
                                }
                            }
                        }
                        outputDone = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        decoder.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
            return estimateBpm(envelope)
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun estimateBpm(levels: List<Double>): Int? {
        if (levels.size < 600) return null
        val onset = DoubleArray(levels.size)
        for (i in 1 until levels.size) onset[i] = max(0.0, levels[i] - levels[i - 1])
        val mean = onset.average()
        for (i in onset.indices) onset[i] = max(0.0, onset[i] - mean)
        val minLag = 6000 / 180 // 10ms frames
        val maxLag = 6000 / 70
        var bestLag = 0
        var bestScore = 0.0
        for (lag in minLag..maxLag) {
            var score = 0.0
            var normA = 0.0
            var normB = 0.0
            var i = lag
            while (i < onset.size) {
                score += onset[i] * onset[i - lag]
                normA += onset[i] * onset[i]
                normB += onset[i - lag] * onset[i - lag]
                i++
            }
            val normalized = if (normA > 0.0 && normB > 0.0)
                score / kotlin.math.sqrt(normA * normB) else 0.0
            if (normalized > bestScore) {
                bestScore = normalized
                bestLag = lag
            }
        }
        if (bestLag == 0 || bestScore < 0.08) return null
        val bpm = (6000.0 / bestLag).toInt()
        return when {
            bpm < 70 -> bpm * 2
            bpm > 180 -> bpm / 2
            else -> bpm
        }.takeIf { it in 70..180 }
    }
}
