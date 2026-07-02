package com.transcripto.core.data

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object AudioChunker {

    private const val TAG = "AudioChunker"
    private const val WAV_HEADER_SIZE = 44

    fun chunkAudio(
        audioBytes: ByteArray,
        filePath: String,
        fileName: String,
        maxChunkSeconds: Int = 25
    ): ChunkedAudio {
        return try {
            if (fileName.endsWith(".wav", ignoreCase = true)) {
                Log.d(TAG, "WAV file detected — using direct split")
                splitWav(audioBytes, maxChunkSeconds)
            } else {
                Log.d(TAG, "Non-WAV file detected ($fileName) — decoding via MediaExtractor")
                decodeAndSplit(filePath, maxChunkSeconds)
            }
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "OOM during chunking for $fileName", e)
            ChunkedAudio(segments = listOf(ChunkedAudio.Segment(0, listOf(audioBytes))))
        } catch (e: Exception) {
            Log.e(TAG, "Chunking failed, returning original bytes: ${e.message}", e)
            ChunkedAudio(segments = listOf(ChunkedAudio.Segment(0, listOf(audioBytes))))
        }
    }

    // ─── WAV direct split ──────────────────────────────────────────────────────

    private fun splitWav(bytes: ByteArray, maxChunkSeconds: Int): ChunkedAudio {
        if (bytes.size < WAV_HEADER_SIZE) {
            return ChunkedAudio(segments = listOf(ChunkedAudio.Segment(0, listOf(bytes))))
        }

        val riff = String(bytes, 0, 4)
        val wave = String(bytes, 8, 4)
        if (riff != "RIFF" || wave != "WAVE") {
            return ChunkedAudio(segments = listOf(ChunkedAudio.Segment(0, listOf(bytes))))
        }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var sampleRate = 44100
        var numChannels = 1
        var bitsPerSample = 16
        var dataOffset = WAV_HEADER_SIZE
        var dataSize = bytes.size - WAV_HEADER_SIZE

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4)
            buf.position(pos + 4)
            val chunkSize = buf.int.toLong() and 0xFFFFFFFFL
            val chunkDataStart = pos + 8

            when (chunkId) {
                "fmt " -> {
                    buf.position(chunkDataStart)
                    buf.short
                    numChannels = buf.short.toInt() and 0xFFFF
                    sampleRate = buf.int
                    buf.int
                    buf.short
                    bitsPerSample = buf.short.toInt() and 0xFFFF
                }
                "data" -> {
                    dataOffset = chunkDataStart
                    dataSize = chunkSize.toInt().coerceAtMost(bytes.size - chunkDataStart)
                }
            }
            pos = (chunkDataStart + chunkSize).toInt()
            if (chunkSize == 0L) break
        }

        val bytesPerSample = bitsPerSample / 8
        val bytesPerSecond = sampleRate * numChannels * bytesPerSample
        if (bytesPerSecond == 0) return ChunkedAudio(segments = listOf(ChunkedAudio.Segment(0, listOf(bytes))))

        val durationSec = dataSize.toDouble() / bytesPerSecond
        Log.d(TAG, "WAV duration: %.2fs".format(durationSec))

        if (durationSec <= maxChunkSeconds) {
            return ChunkedAudio(segments = listOf(ChunkedAudio.Segment(0, listOf(bytes))))
        }

        val rawChunkBytes = (maxChunkSeconds * bytesPerSecond).let { it - (it % (numChannels * bytesPerSample)) }
        val chunks = mutableListOf<ByteArray>()
        var offset = dataOffset
        val end = dataOffset + dataSize

        while (offset < end) {
            val remaining = end - offset
            val chunkPcmSize = rawChunkBytes.coerceAtMost(remaining)
            val pcmSlice = bytes.copyOfRange(offset, offset + chunkPcmSize)
            chunks.add(buildWav(pcmSlice, numChannels, sampleRate, bitsPerSample))
            offset += chunkPcmSize
        }

        Log.d(TAG, "Split into ${chunks.size} chunk(s)")
        return ChunkedAudio(segments = listOf(ChunkedAudio.Segment(0, chunks)))
    }

    // ─── MediaExtractor decode ─────────────────────────────────────────────────

    private fun decodeAndSplit(filePath: String, maxChunkSeconds: Int): ChunkedAudio {
        val extractor = MediaExtractor()
        extractor.setDataSource(filePath)

        var audioTrackIndex = -1
        var inputFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                audioTrackIndex = i
                inputFormat = fmt
                break
            }
        }

        if (audioTrackIndex < 0 || inputFormat == null) {
            Log.e(TAG, "No audio track found")
            extractor.release()
            return ChunkedAudio(emptyList())
        }

        extractor.selectTrack(audioTrackIndex)
        val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
        Log.d(TAG, "Decoding track: mime=$mime")

        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(inputFormat, null, null, 0)
        codec.start()

        var outputSampleRate = 44100
        var outputChannels = 1

        val bufferInfo = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false

        val pcmStream = ByteArrayOutputStream()

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inputIdx = codec.dequeueInputBuffer(10_000L)
                    if (inputIdx >= 0) {
                        val inputBuf = codec.getInputBuffer(inputIdx)!!
                        val sampleSize = extractor.readSampleData(inputBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inputIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outputIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outputIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        outputSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        outputChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        Log.d(TAG, "Output format: sr=$outputSampleRate, ch=$outputChannels")
                    }
                    outputIdx >= 0 -> {
                        val outputBuf = codec.getOutputBuffer(outputIdx)!!
                        val pcmBytes = ByteArray(bufferInfo.size)
                        outputBuf.get(pcmBytes)
                        pcmStream.write(pcmBytes)
                        codec.releaseOutputBuffer(outputIdx, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            codec.stop()
            codec.release()
            extractor.release()
        }

        val pcmArray = pcmStream.toByteArray()
        val bitsPerSample = 16
        val bytesPerSample = bitsPerSample / 8
        val bytesPerSecond = outputSampleRate * outputChannels * bytesPerSample

        if (bytesPerSecond == 0 || pcmArray.isEmpty()) {
            Log.e(TAG, "Decoded PCM is empty")
            return ChunkedAudio(emptyList())
        }

        val durationSec = pcmArray.size.toDouble() / bytesPerSecond
        Log.d(TAG, "Decoded PCM: ${pcmArray.size} bytes, duration=%.2fs".format(durationSec))

        val rawChunkBytes = (maxChunkSeconds * bytesPerSecond).let { it - (it % (outputChannels * bytesPerSample)) }
        val chunks = mutableListOf<ByteArray>()
        var offset = 0

        while (offset < pcmArray.size) {
            val remaining = pcmArray.size - offset
            val chunkPcmSize = rawChunkBytes.coerceAtMost(remaining)
            val pcmSlice = pcmArray.copyOfRange(offset, offset + chunkPcmSize)
            chunks.add(buildWav(pcmSlice, outputChannels, outputSampleRate, bitsPerSample))
            offset += chunkPcmSize
        }

        Log.d(TAG, "Split into ${chunks.size} chunk(s)")
        return ChunkedAudio(segments = listOf(ChunkedAudio.Segment(0, chunks)))
    }

    // ─── WAV header builder ───────────────────────────────────────────────────

    private fun buildWav(pcmData: ByteArray, numChannels: Int, sampleRate: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * numChannels * bitsPerSample / 8
        val blockAlign = numChannels * bitsPerSample / 8
        val dataSize = pcmData.size
        val out = ByteArray(WAV_HEADER_SIZE + dataSize)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)

        buf.put("RIFF".toByteArray())
        buf.putInt(WAV_HEADER_SIZE - 8 + dataSize)
        buf.put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray())
        buf.putInt(16)
        buf.putShort(1)
        buf.putShort(numChannels.toShort())
        buf.putInt(sampleRate)
        buf.putInt(byteRate)
        buf.putShort(blockAlign.toShort())
        buf.putShort(bitsPerSample.toShort())
        buf.put("data".toByteArray())
        buf.putInt(dataSize)
        buf.put(pcmData)

        return out
    }
}
