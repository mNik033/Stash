package com.stash.core.data.audio

import com.google.common.truth.Truth.assertThat
import com.stash.core.common.platform.AppPaths
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files

class DesktopAudioTagReaderTest {

    private lateinit var tempDir: File
    private lateinit var reader: DesktopAudioTagReader

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("stash_tag_reader_test_").toFile()
        val appPaths = object : AppPaths {
            override val filesDir: File = File(tempDir, "files").apply { mkdirs() }
            override val cacheDir: File = File(tempDir, "cache").apply { mkdirs() }
            override val noBackupFilesDir: File = File(tempDir, "nobackup").apply { mkdirs() }
            override fun getDatabasePath(name: String): File = File(tempDir, name)
        }
        reader = DesktopAudioTagReader(appPaths)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun readsFlacStreamInfoVorbisCommentsAndEmbeddedPicture() {
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)
        val flacFile = File(tempDir, "01 - Ignored Filename.flac")
        flacFile.writeBytes(
            buildSyntheticFlac(
                sampleRate = 44100,
                bitsPerSample = 16,
                totalSamples = 44100L * 12L, // 12 seconds
                comments = listOf(
                    "TITLE=Around the World",
                    "ARTIST=Daft Punk",
                    "ALBUM=Homework",
                    "ALBUMARTIST=Daft Punk",
                ),
                pictureBytes = fakePng,
            ),
        )

        val tags = reader.read(flacFile)

        assertThat(tags.title).isEqualTo("Around the World")
        assertThat(tags.artist).isEqualTo("Daft Punk")
        assertThat(tags.album).isEqualTo("Homework")
        assertThat(tags.albumArtist).isEqualTo("Daft Punk")
        assertThat(tags.durationMs).isEqualTo(12_000L)
        assertThat(tags.sampleRateHz).isEqualTo(44100)
        assertThat(tags.bitsPerSample).isEqualTo(16)
        assertThat(tags.format).isEqualTo("flac")
        assertThat(tags.artworkBytes).isEqualTo(fakePng)
    }

    @Test
    fun readsMp3Id3v23TextFramesAndApicArtwork() {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 9, 8, 7, 6)
        val mp3File = File(tempDir, "ignored.mp3")
        mp3File.writeBytes(
            buildSyntheticId3v23Mp3(
                title = "Digital Love",
                artist = "Daft Punk",
                album = "Discovery",
                albumArtist = "Daft Punk",
                artwork = fakeJpeg,
            ),
        )

        val tags = reader.read(mp3File)

        assertThat(tags.title).isEqualTo("Digital Love")
        assertThat(tags.artist).isEqualTo("Daft Punk")
        assertThat(tags.album).isEqualTo("Discovery")
        assertThat(tags.albumArtist).isEqualTo("Daft Punk")
        assertThat(tags.format).isEqualTo("mp3")
        assertThat(tags.artworkBytes).isEqualTo(fakeJpeg)
    }

    @Test
    fun fallsBackToFilenameWhenFileHasNoTags() {
        val file1 = File(tempDir, "07 - Radiohead - Reckoner.mp3")
        file1.writeBytes(ByteArray(32))

        val tags1 = reader.read(file1)
        assertThat(tags1.artist).isEqualTo("Radiohead")
        assertThat(tags1.title).isEqualTo("Reckoner")

        val file2 = File(tempDir, "Untitled Jam.flac")
        file2.writeBytes(ByteArray(32))

        val tags2 = reader.read(file2, unknownArtist = "Unknown Artist")
        assertThat(tags2.artist).isEqualTo("Unknown Artist")
        assertThat(tags2.title).isEqualTo("Untitled Jam")
    }

    // ── Synthetic audio container builders ──────────────────────────────────

    private fun buildSyntheticFlac(
        sampleRate: Int,
        bitsPerSample: Int,
        totalSamples: Long,
        comments: List<String>,
        pictureBytes: ByteArray,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(StandardCharsets.US_ASCII))

        // Block 0: STREAMINFO (34 bytes)
        val streamInfo = ByteArray(34)
        // Bytes 10..17: 20-bit sampleRate | 3-bit (channels-1) | 5-bit (bps-1) | 36-bit totalSamples
        val channelsMinusOne = 1 // stereo
        val bpsMinusOne = bitsPerSample - 1
        val packed: Long = ((sampleRate.toLong() and 0xFFFFFL) shl 44) or
            ((channelsMinusOne.toLong() and 0x7L) shl 41) or
            ((bpsMinusOne.toLong() and 0x1FL) shl 36) or
            (totalSamples and 0xFFFFFFFFFL)
        for (i in 0 until 8) {
            streamInfo[10 + i] = ((packed ushr (56 - i * 8)) and 0xFFL).toByte()
        }
        writeFlacBlock(out, blockType = 0, isLast = false, payload = streamInfo)

        // Block 4: VORBIS_COMMENT
        val vc = ByteArrayOutputStream()
        val vendor = "stash-test".toByteArray(StandardCharsets.UTF_8)
        writeU32LE(vc, vendor.size)
        vc.write(vendor)
        writeU32LE(vc, comments.size)
        for (c in comments) {
            val bytes = c.toByteArray(StandardCharsets.UTF_8)
            writeU32LE(vc, bytes.size)
            vc.write(bytes)
        }
        writeFlacBlock(out, blockType = 4, isLast = false, payload = vc.toByteArray())

        // Block 6: PICTURE (last)
        val pic = ByteArrayOutputStream()
        writeU32BE(pic, 3) // Front cover
        val mime = "image/png".toByteArray(StandardCharsets.US_ASCII)
        writeU32BE(pic, mime.size)
        pic.write(mime)
        writeU32BE(pic, 0) // description length
        writeU32BE(pic, 100) // width
        writeU32BE(pic, 100) // height
        writeU32BE(pic, 24) // color depth
        writeU32BE(pic, 0) // indexed colors
        writeU32BE(pic, pictureBytes.size)
        pic.write(pictureBytes)
        writeFlacBlock(out, blockType = 6, isLast = true, payload = pic.toByteArray())

        return out.toByteArray()
    }

    private fun writeFlacBlock(out: ByteArrayOutputStream, blockType: Int, isLast: Boolean, payload: ByteArray) {
        val first = (if (isLast) 0x80 else 0x00) or (blockType and 0x7F)
        out.write(first)
        out.write((payload.size ushr 16) and 0xFF)
        out.write((payload.size ushr 8) and 0xFF)
        out.write(payload.size and 0xFF)
        out.write(payload)
    }

    private fun writeU32LE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    private fun writeU32BE(out: ByteArrayOutputStream, v: Int) {
        out.write((v ushr 24) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    private fun buildSyntheticId3v23Mp3(
        title: String,
        artist: String,
        album: String,
        albumArtist: String,
        artwork: ByteArray,
    ): ByteArray {
        val frames = ByteArrayOutputStream()
        fun writeTextFrame(id: String, value: String) {
            val payload = ByteArrayOutputStream().apply {
                write(3) // UTF-8
                write(value.toByteArray(StandardCharsets.UTF_8))
            }.toByteArray()
            frames.write(id.toByteArray(StandardCharsets.ISO_8859_1))
            writeU32BE(frames, payload.size)
            frames.write(0)
            frames.write(0)
            frames.write(payload)
        }
        writeTextFrame("TIT2", title)
        writeTextFrame("TPE1", artist)
        writeTextFrame("TALB", album)
        writeTextFrame("TPE2", albumArtist)

        val apicPayload = ByteArrayOutputStream().apply {
            write(0) // ISO-8859-1
            write("image/jpeg".toByteArray(StandardCharsets.ISO_8859_1))
            write(0) // MIME null terminator
            write(3) // Cover (front)
            write(0) // empty description null terminator
            write(artwork)
        }.toByteArray()
        frames.write("APIC".toByteArray(StandardCharsets.ISO_8859_1))
        writeU32BE(frames, apicPayload.size)
        frames.write(0)
        frames.write(0)
        frames.write(apicPayload)

        val frameBytes = frames.toByteArray()
        val tagSize = frameBytes.size
        val out = ByteArrayOutputStream()
        out.write("ID3".toByteArray(StandardCharsets.ISO_8859_1))
        out.write(3) // v2.3
        out.write(0) // minor
        out.write(0) // flags
        // Syncsafe tag size
        out.write((tagSize ushr 21) and 0x7F)
        out.write((tagSize ushr 14) and 0x7F)
        out.write((tagSize ushr 7) and 0x7F)
        out.write(tagSize and 0x7F)
        out.write(frameBytes)
        return out.toByteArray()
    }
}
