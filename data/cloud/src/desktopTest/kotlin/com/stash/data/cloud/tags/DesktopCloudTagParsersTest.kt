package com.stash.data.cloud.tags

import com.google.common.truth.Truth.assertThat
import com.stash.data.cloud.scan.CloudFiles
import com.stash.data.cloud.scan.CloudMetadataFallbacks
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DesktopCloudTagParsersTest {

    private class BytesReader(private val data: ByteArray) : RangeReader {
        override val size: Long = data.size.toLong()
        override suspend fun read(offset: Long, length: Int): ByteArray {
            val start = offset.toInt().coerceIn(0, data.size)
            val end = (start + length).coerceAtMost(data.size)
            return data.copyOfRange(start, end)
        }
    }

    @Test
    fun `FLAC range parser extracts stream info and vorbis comments`(): Unit = runBlocking {
        val flac = buildMinimalFlac(
            sampleRate = 96000,
            bitsPerSample = 24,
            totalSamples = 96000L * 180L,
            comments = listOf("TITLE=Nude", "ARTIST=Radiohead", "ALBUM=In Rainbows", "TRACKNUMBER=3/10"),
        )
        val tags = TagReader.read(BytesReader(flac))
        assertThat(tags.title).isEqualTo("Nude")
        assertThat(tags.artist).isEqualTo("Radiohead")
        assertThat(tags.album).isEqualTo("In Rainbows")
        assertThat(tags.trackNumber).isEqualTo(3)
        assertThat(tags.sampleRateHz).isEqualTo(96000)
        assertThat(tags.bitsPerSample).isEqualTo(24)
        assertThat(tags.durationMs).isEqualTo(180_000L)
        assertThat(tags.codec).isEqualTo("flac")
    }

    @Test
    fun `ID3v2 range parser extracts title artist and album`(): Unit = runBlocking {
        val id3 = buildMinimalId3v23(
            "TIT2" to "Motion Picture Soundtrack",
            "TPE1" to "Radiohead",
            "TALB" to "Kid A",
            "TRCK" to "10",
        )
        val tags = TagReader.read(BytesReader(id3))
        assertThat(tags.title).isEqualTo("Motion Picture Soundtrack")
        assertThat(tags.artist).isEqualTo("Radiohead")
        assertThat(tags.album).isEqualTo("Kid A")
        assertThat(tags.trackNumber).isEqualTo(10)
    }

    @Test
    fun `CloudFiles and CloudMetadataFallbacks classify audio and parse filenames`() {
        assertThat(CloudFiles.isAudio("01 - Reckoner.flac", null)).isTrue()
        assertThat(CloudFiles.isAudio("cover.jpg", "image/jpeg")).isFalse()
        assertThat(CloudFiles.coverRank("cover.jpg")).isEqualTo(0)
        assertThat(CloudFiles.formatFor("song.m4a", "alac")).isEqualTo("alac")

        val meta = CloudMetadataFallbacks.resolve(AudioTags.EMPTY, "07 - Reckoner.flac", listOf("Radiohead", "In Rainbows"))
        assertThat(meta.title).isEqualTo("Reckoner")
        assertThat(meta.artist).isEqualTo("Radiohead")
        assertThat(meta.album).isEqualTo("In Rainbows")
    }

    private fun buildMinimalFlac(
        sampleRate: Int,
        bitsPerSample: Int,
        totalSamples: Long,
        comments: List<String>,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(Charsets.US_ASCII))

        // STREAMINFO block (type 0, not last -> 0x00, length 34)
        val streamInfo = ByteArray(34)
        // Bytes 10..17 pack: sampleRate (20 bits) | channels-1 (3 bits) | bps-1 (5 bits) | totalSamples (36 bits)
        val channels = 2
        val packed: Long =
            ((sampleRate.toLong() and 0xFFFFFL) shl 44) or
                (((channels - 1).toLong() and 0x7L) shl 41) or
                (((bitsPerSample - 1).toLong() and 0x1FL) shl 36) or
                (totalSamples and 0xFFFFFFFFFL)
        val bb = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(packed).array()
        System.arraycopy(bb, 0, streamInfo, 10, 8)
        out.write(0x00)
        out.write(byteArrayOf(0, 0, 34))
        out.write(streamInfo)

        // VORBIS_COMMENT block (type 4, last -> 0x84)
        val vc = ByteArrayOutputStream()
        fun writeLe32(v: Int) = vc.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array())
        val vendor = "stash-test".toByteArray(Charsets.UTF_8)
        writeLe32(vendor.size)
        vc.write(vendor)
        writeLe32(comments.size)
        for (c in comments) {
            val bytes = c.toByteArray(Charsets.UTF_8)
            writeLe32(bytes.size)
            vc.write(bytes)
        }
        val vcBytes = vc.toByteArray()
        out.write(0x84)
        out.write(byteArrayOf(((vcBytes.size shr 16) and 0xFF).toByte(), ((vcBytes.size shr 8) and 0xFF).toByte(), (vcBytes.size and 0xFF).toByte()))
        out.write(vcBytes)
        return out.toByteArray()
    }

    private fun buildMinimalId3v23(vararg frames: Pair<String, String>): ByteArray {
        val body = ByteArrayOutputStream()
        for ((id, text) in frames) {
            val payload = byteArrayOf(0x03) + text.toByteArray(Charsets.UTF_8) // UTF-8
            body.write(id.toByteArray(Charsets.US_ASCII))
            body.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(payload.size).array())
            body.write(byteArrayOf(0, 0))
            body.write(payload)
        }
        val bodyBytes = body.toByteArray()
        val size = bodyBytes.size
        val syncSafe = byteArrayOf(
            ((size shr 21) and 0x7F).toByte(),
            ((size shr 14) and 0x7F).toByte(),
            ((size shr 7) and 0x7F).toByte(),
            (size and 0x7F).toByte(),
        )
        val out = ByteArrayOutputStream()
        out.write("ID3".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(3, 0, 0))
        out.write(syncSafe)
        out.write(bodyBytes)
        return out.toByteArray()
    }
}
