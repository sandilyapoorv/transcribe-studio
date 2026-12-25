package com.transcribestudio.app.engine

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor

data class DecodedAudio(
    val samples: FloatArray,
    val durationSeconds: Double,
)

object AudioDecoder {
    private const val TARGET_SAMPLE_RATE = 16000
    private const val MAX_SAMPLES = TARGET_SAMPLE_RATE * 60 * 45 // Cap at ~45 min to protect phone RAM

    suspend fun decodeFromUri(
        context: Context,
        uri: Uri,
        onProgress: (Int, String) -> Unit,
    ): DecodedAudio = withContext(Dispatchers.IO) {
        onProgress(12, "Reading media audio track...")
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            decodeWithExtractor(extractor, onProgress)
        } finally {
            extractor.release()
        }
    }

    suspend fun decodeFromFile(
        file: File,
        onProgress: (Int, String) -> Unit,
    ): DecodedAudio = withContext(Dispatchers.IO) {
        onProgress(28, "Decoding audio stream on device...")
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            decodeWithExtractor(extractor, onProgress)
        } finally {
            extractor.release()
        }
    }

    private fun decodeWithExtractor(
        extractor: MediaExtractor,
        onProgress: (Int, String) -> Unit,
    ): DecodedAudio {
        var audioTrackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val tf = extractor.getTrackFormat(i)
            val mime = tf.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                audioTrackIndex = i
                format = tf
                break
            }
        }
        if (audioTrackIndex < 0 || format == null) {
            throw IllegalArgumentException("No audio track found in this file.")
        }

        val mime = format.getString(MediaFormat.KEY_MIME)
            ?: throw IllegalArgumentException("Unsupported audio format.")
        var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        } else {
            TARGET_SAMPLE_RATE
        }
        var channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        } else {
            1
        }
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
            format.getLong(MediaFormat.KEY_DURATION)
        } else {
            0L
        }
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

        extractor.selectTrack(audioTrackIndex)
        val codec = MediaCodec.createDecoderByType(mime)
        val monoChunks = ArrayList<FloatArray>()
        var totalRawMono = 0L

        try {
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastReportedPct = -1

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    size,
                                    extractor.sampleTime,
                                    0
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }

                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = pcmToMonoFloat(outBuf, channelCount, pcmEncoding)
                            if (chunk.isNotEmpty()) {
                                monoChunks.add(chunk)
                                totalRawMono += chunk.size
                            }
                        }

                        if (durationUs > 0 && bufferInfo.presentationTimeUs > 0) {
                            val ratio = (bufferInfo.presentationTimeUs.toDouble() / durationUs.toDouble())
                                .coerceIn(0.0, 1.0)
                            val pct = 15 + (ratio * 25).toInt()
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct, "Decoding audio (${(ratio * 100).toInt()}%)...")
                            }
                        }

                        codec.releaseOutputBuffer(outIdx, false)

                        val estimated16k = (totalRawMono.toDouble() * TARGET_SAMPLE_RATE) / sampleRate.coerceAtLeast(1)
                        if (estimated16k >= MAX_SAMPLES) {
                            outputDone = true
                        }
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }

        if (totalRawMono <= 0L) {
            throw IllegalStateException("No decodable audio samples found.")
        }

        val mono = FloatArray(totalRawMono.toInt())
        var offset = 0
        for (chunk in monoChunks) {
            chunk.copyInto(mono, offset)
            offset += chunk.size
        }

        onProgress(40, "Resampling to 16 kHz mono...")
        val resampled = if (sampleRate == TARGET_SAMPLE_RATE) {
            mono
        } else {
            resampleLinear(mono, sampleRate, TARGET_SAMPLE_RATE)
        }

        val trimmed = if (resampled.size > MAX_SAMPLES) {
            resampled.copyOf(MAX_SAMPLES)
        } else {
            resampled
        }
        val durationSec = trimmed.size.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        return DecodedAudio(samples = trimmed, durationSeconds = durationSec)
    }

    private fun pcmToMonoFloat(buffer: ByteBuffer, channels: Int, encoding: Int): FloatArray {
        val safeChannels = channels.coerceAtLeast(1)
        val ordered = buffer.slice().order(ByteOrder.LITTLE_ENDIAN)

        return if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val totalFloats = ordered.remaining() / 4
            val frames = totalFloats / safeChannels
            val out = FloatArray(frames)
            for (f in 0 until frames) {
                var sum = 0f
                for (c in 0 until safeChannels) {
                    sum += ordered.float
                }
                out[f] = (sum / safeChannels).coerceIn(-1f, 1f)
            }
            out
        } else {
            val totalShorts = ordered.remaining() / 2
            val frames = totalShorts / safeChannels
            val out = FloatArray(frames)
            for (f in 0 until frames) {
                var sum = 0f
                for (c in 0 until safeChannels) {
                    sum += ordered.short / 32768f
                }
                out[f] = (sum / safeChannels).coerceIn(-1f, 1f)
            }
            out
        }
    }

    private fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (input.isEmpty() || srcRate <= 0) return FloatArray(0)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = ((input.size.toDouble() / ratio).toInt()).coerceAtLeast(1)
        val out = FloatArray(outLen)
        val lastIdx = input.size - 1
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = floor(srcPos).toInt().coerceIn(0, lastIdx)
            val idx1 = (idx0 + 1).coerceAtMost(lastIdx)
            val frac = (srcPos - idx0).toFloat()
            out[i] = input[idx0] + (input[idx1] - input[idx0]) * frac
        }
        return out
    }
}
