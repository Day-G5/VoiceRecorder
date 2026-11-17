package com.dextral.recorder.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import com.dextral.recorder.core.Adts
import com.dextral.recorder.core.QualityPreset
import com.dextral.recorder.core.Wav
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Receives PCM from the recorder and writes it incrementally to disk. */
interface PcmSink {
    fun write(buf: ShortArray, count: Int)

    /** Pushes buffered data to disk (called on pause and about once a second). */
    fun flush()

    /** Finishes the stream. The file stays a valid stream (WAV with patched header / ADTS) afterwards. */
    fun close()

    companion object {
        fun create(preset: QualityPreset, file: File): PcmSink = if (preset.wav) WavSink(file, preset) else AacSink(file, preset)
    }
}

private fun toBytes(buf: ShortArray, count: Int, scratch: ByteArray): ByteArray {
    val out = if (scratch.size >= count * 2) scratch else ByteArray(count * 2)
    ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(buf, 0, count)
    return out
}

class WavSink(private val file: File, private val preset: QualityPreset) : PcmSink {
    private val out = BufferedOutputStream(FileOutputStream(file), 64 * 1024)
    private var dataBytes = 0L
    private var scratch = ByteArray(0)

    init {
        out.write(Wav.header(0, preset.sampleRate, preset.channels))
        out.flush()
    }

    override fun write(buf: ShortArray, count: Int) {
        scratch = toBytes(buf, count, scratch)
        out.write(scratch, 0, count * 2)
        dataBytes += count * 2L
    }

    override fun flush() = out.flush()

    override fun close() {
        out.flush()
        out.close()
        RandomAccessFile(file, "rw").use { it.write(Wav.header(dataBytes, preset.sampleRate, preset.channels)) }
    }
}

/** PCM -> MediaCodec AAC-LC -> ADTS frames appended to [file]. */
class AacSink(file: File, private val preset: QualityPreset) : PcmSink {
    private val out = BufferedOutputStream(FileOutputStream(file), 32 * 1024)
    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private var ptsUs = 0L
    private var scratch = ByteArray(0)

    init {
        var created: MediaCodec? = null
        // Some low-end encoders reject the highest bitrate: fall back instead of failing to record.
        for (bitrate in listOf(preset.bitrate, 128_000, 64_000).distinct()) {
            val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            try {
                val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, preset.sampleRate, preset.channels).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
                }
                c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                c.start()
                created = c
                break
            } catch (e: Exception) {
                runCatching { c.release() }
            }
        }
        codec = created ?: throw IllegalStateException("No AAC encoder available")
    }

    override fun write(buf: ShortArray, count: Int) {
        scratch = toBytes(buf, count, scratch)
        var off = 0
        val total = count * 2
        while (off < total) {
            val idx = codec.dequeueInputBuffer(10_000)
            if (idx < 0) { drain(0); continue }
            val ib = codec.getInputBuffer(idx)!!
            ib.clear()
            val n = minOf(ib.remaining(), total - off) and 1.inv()
            ib.put(scratch, off, n)
            codec.queueInputBuffer(idx, 0, n, ptsUs, 0)
            ptsUs += (n / 2) * 1_000_000L / preset.sampleRate
            off += n
            drain(0)
        }
    }

    private fun drain(timeoutUs: Long): Boolean {
        while (true) {
            val i = codec.dequeueOutputBuffer(info, timeoutUs)
            when {
                i >= 0 -> {
                    val eos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                        val ob = codec.getOutputBuffer(i)!!
                        ob.position(info.offset); ob.limit(info.offset + info.size)
                        val frame = ByteArray(info.size)
                        ob.get(frame)
                        out.write(Adts.header(frame.size, preset.sampleRate, preset.channels))
                        out.write(frame)
                    }
                    codec.releaseOutputBuffer(i, false)
                    if (eos) return true
                }
                i == MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                else -> Unit // format / buffers changed
            }
        }
    }

    override fun flush() = out.flush()

    override fun close() {
        try {
            var queued = false
            var tries = 0
            while (!queued && tries++ < 100) {
                val idx = codec.dequeueInputBuffer(10_000)
                if (idx >= 0) {
                    codec.queueInputBuffer(idx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    queued = true
                } else drain(0)
            }
            tries = 0
            while (queued && tries++ < 100 && !drain(10_000)) Unit
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            out.flush()
            out.close()
        }
    }
}
