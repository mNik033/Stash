package com.stash.core.data.audio

import com.stash.core.common.Log
import com.stash.core.common.platform.AppPaths
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

data class AudioFileTags(
    val title: String,
    val artist: String,
    val album: String = "",
    val albumArtist: String = "",
    val durationMs: Long = 0L,
    val format: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int? = null,
    val bitsPerSample: Int? = null,
    val artworkBytes: ByteArray? = null,
)

/**
 * Pure-Kotlin + ffprobe/ffmpeg audio metadata & embedded artwork reader for Desktop.
 *
 * Fast path parses FLAC (`STREAMINFO`, `VORBIS_COMMENT`, `PICTURE`) and MP3 (`ID3v2.3`/`2.4`)
 * headers directly in memory with zero subprocess overhead, falling back to `ffprobe` / `ffmpeg`
 * for M4A, OGG, Opus, WAV, or missing duration/art fields.
 */
@Singleton
class DesktopAudioTagReader @Inject constructor(
    private val appPaths: AppPaths,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun read(file: File, unknownArtist: String = "Unknown Artist"): AudioFileTags {
        val ext = file.extension.lowercase()
        val stem = file.nameWithoutExtension

        val native = when (ext) {
            "flac" -> runCatching { readFlacTags(file) }.getOrNull()
            "mp3" -> runCatching { readId3v2Tags(file) }.getOrNull()
            else -> null
        }

        // Fall back to ffprobe if format wasn't natively parsed or duration/tags are missing.
        val needsProbe = native == null || native.durationMs <= 0L || (native.title.isNullOrBlank() && native.artist.isNullOrBlank())
        val probed = if (needsProbe) runCatching { readWithFfprobe(file) }.getOrNull() else null

        var artwork = native?.artworkBytes
        if (artwork == null && probed?.hasAttachedPic == true) {
            artwork = runCatching { extractArtworkWithFfmpeg(file) }.getOrNull()
        }

        val rawTitle = native?.title?.takeIf { it.isNotBlank() }
            ?: probed?.title?.takeIf { it.isNotBlank() }
        val rawArtist = native?.artist?.takeIf { it.isNotBlank() }
            ?: probed?.artist?.takeIf { it.isNotBlank() }

        val (fallbackArtist, fallbackTitle) = parseFilename(stem, unknownArtist)
        val title = rawTitle ?: fallbackTitle
        val artist = rawArtist ?: fallbackArtist
        val album = native?.album?.takeIf { it.isNotBlank() }
            ?: probed?.album?.takeIf { it.isNotBlank() }
            ?: ""
        val albumArtist = native?.albumArtist?.takeIf { it.isNotBlank() }
            ?: probed?.albumArtist?.takeIf { it.isNotBlank() }
            ?: ""
        val durationMs = (native?.durationMs ?: 0L).takeIf { it > 0L } ?: (probed?.durationMs ?: 0L)
        val sampleRate = native?.sampleRateHz ?: probed?.sampleRateHz
        val bitDepth = native?.bitsPerSample ?: probed?.bitsPerSample
        val bitrate = (native?.bitrateKbps ?: 0).takeIf { it > 0 }
            ?: (probed?.bitrateKbps ?: 0).takeIf { it > 0 }
            ?: if (durationMs > 0L && file.length() > 0L) {
                ((file.length() * 8L) / durationMs).toInt()
            } else {
                0
            }

        return AudioFileTags(
            title = title,
            artist = artist,
            album = album,
            albumArtist = albumArtist,
            durationMs = durationMs,
            format = (probed?.format?.takeIf { it.isNotBlank() } ?: ext).lowercase(),
            bitrateKbps = bitrate,
            sampleRateHz = sampleRate,
            bitsPerSample = bitDepth,
            artworkBytes = artwork?.takeIf { it.isNotEmpty() && it.size <= MAX_ARTWORK_BYTES },
        )
    }

    private fun parseFilename(stem: String, unknownArtist: String): Pair<String, String> {
        val cleaned = stem.replace(Regex("""^\d{1,3}\s*[-._]\s*"""), "").trim()
        val sep = cleaned.indexOf(" - ")
        return if (sep > 0 && sep + 3 < cleaned.length) {
            cleaned.substring(0, sep).trim() to cleaned.substring(sep + 3).trim()
        } else {
            unknownArtist to cleaned.ifBlank { stem }
        }
    }

    private data class PartialTags(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val albumArtist: String? = null,
        val durationMs: Long = 0L,
        val format: String? = null,
        val bitrateKbps: Int = 0,
        val sampleRateHz: Int? = null,
        val bitsPerSample: Int? = null,
        val artworkBytes: ByteArray? = null,
        val hasAttachedPic: Boolean = false,
    )

    // ── Native FLAC parser (STREAMINFO + VORBIS_COMMENT + PICTURE) ─────────

    private fun readFlacTags(file: File): PartialTags? {
        val flacInfo = FlacHeaderParser.parse(file.absolutePath)
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var albumArtist: String? = null
        var artwork: ByteArray? = null

        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 4) return null
            val magic = ByteArray(4)
            raf.readFully(magic)
            if (magic[0] != 'f'.code.toByte() || magic[1] != 'L'.code.toByte() ||
                magic[2] != 'a'.code.toByte() || magic[3] != 'C'.code.toByte()
            ) {
                return null
            }

            var isLast = false
            var blocksRead = 0
            while (!isLast && blocksRead < 64 && raf.filePointer + 4 <= raf.length()) {
                blocksRead++
                val header = ByteArray(4)
                raf.readFully(header)
                val first = header[0].toInt() and 0xFF
                isLast = (first and 0x80) != 0
                val blockType = first and 0x7F
                val length = ((header[1].toInt() and 0xFF) shl 16) or
                    ((header[2].toInt() and 0xFF) shl 8) or
                    (header[3].toInt() and 0xFF)

                if (length < 0 || raf.filePointer + length > raf.length()) break

                when (blockType) {
                    4 -> { // VORBIS_COMMENT
                        if (length <= MAX_METADATA_BLOCK_BYTES) {
                            val data = ByteArray(length)
                            raf.readFully(data)
                            val comments = parseVorbisComments(data)
                            title = comments["TITLE"] ?: title
                            artist = comments["ARTIST"] ?: artist
                            album = comments["ALBUM"] ?: album
                            albumArtist = comments["ALBUMARTIST"] ?: comments["ALBUM ARTIST"] ?: albumArtist
                        } else {
                            raf.skipBytes(length)
                        }
                    }
                    6 -> { // PICTURE
                        if (artwork == null && length in 32..MAX_ARTWORK_BYTES) {
                            val data = ByteArray(length)
                            raf.readFully(data)
                            artwork = parseFlacPicture(data)
                        } else {
                            raf.skipBytes(length)
                        }
                    }
                    else -> raf.skipBytes(length)
                }
            }
        }

        val durationMs = flacInfo?.durationMs ?: 0L
        val bitrateKbps = if (durationMs > 0L) ((file.length() * 8L) / durationMs).toInt() else 0
        return PartialTags(
            title = title,
            artist = artist,
            album = album,
            albumArtist = albumArtist,
            durationMs = durationMs,
            format = "flac",
            bitrateKbps = bitrateKbps,
            sampleRateHz = flacInfo?.sampleRateHz?.takeIf { it > 0 },
            bitsPerSample = flacInfo?.bitsPerSample?.takeIf { it in 8..32 },
            artworkBytes = artwork,
        )
    }

    private fun parseVorbisComments(data: ByteArray): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var pos = 0
        fun readU32LE(): Int {
            if (pos + 4 > data.size) return -1
            val v = (data[pos].toInt() and 0xFF) or
                ((data[pos + 1].toInt() and 0xFF) shl 8) or
                ((data[pos + 2].toInt() and 0xFF) shl 16) or
                ((data[pos + 3].toInt() and 0xFF) shl 24)
            pos += 4
            return v
        }
        val vendorLen = readU32LE()
        if (vendorLen < 0 || pos + vendorLen > data.size) return out
        pos += vendorLen
        val count = readU32LE()
        if (count <= 0) return out
        repeat(count.coerceAtMost(256)) {
            val len = readU32LE()
            if (len < 0 || pos + len > data.size) return out
            val entry = String(data, pos, len, StandardCharsets.UTF_8)
            pos += len
            val eq = entry.indexOf('=')
            if (eq > 0) {
                val key = entry.substring(0, eq).uppercase()
                val value = entry.substring(eq + 1).trim()
                if (value.isNotEmpty() && key !in out) {
                    out[key] = value
                }
            }
        }
        return out
    }

    private fun parseFlacPicture(data: ByteArray): ByteArray? {
        var pos = 0
        fun readU32BE(): Int {
            if (pos + 4 > data.size) return -1
            val v = ((data[pos].toInt() and 0xFF) shl 24) or
                ((data[pos + 1].toInt() and 0xFF) shl 16) or
                ((data[pos + 2].toInt() and 0xFF) shl 8) or
                (data[pos + 3].toInt() and 0xFF)
            pos += 4
            return v
        }
        if (readU32BE() < 0) return null // picture type
        val mimeLen = readU32BE()
        if (mimeLen < 0 || pos + mimeLen > data.size) return null
        pos += mimeLen
        val descLen = readU32BE()
        if (descLen < 0 || pos + descLen + 16 > data.size) return null
        pos += descLen + 16 // skip description + width, height, depth, indexed colors
        val picLen = readU32BE()
        if (picLen <= 0 || pos + picLen > data.size) return null
        return data.copyOfRange(pos, pos + picLen)
    }

    // ── Native ID3v2.3 / ID3v2.4 parser for MP3 ────────────────────────────

    private fun readId3v2Tags(file: File): PartialTags? {
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var albumArtist: String? = null
        var artwork: ByteArray? = null

        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 10) return null
            val header = ByteArray(10)
            raf.readFully(header)
            if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                return null
            }
            val major = header[3].toInt() and 0xFF
            if (major !in 3..4) return null
            val flags = header[5].toInt() and 0xFF
            val tagSize = syncSafeInt(header, 6)
            if (tagSize <= 0) return null

            val limit = minOf(10L + tagSize.toLong(), raf.length(), 10L + MAX_ARTWORK_BYTES + MAX_METADATA_BLOCK_BYTES)
            // Skip extended header if present
            if ((flags and 0x40) != 0 && raf.filePointer + 4 <= limit) {
                val extBuf = ByteArray(4)
                raf.readFully(extBuf)
                val extSize = if (major == 4) syncSafeInt(extBuf, 0) - 4 else readIntBE(extBuf, 0)
                if (extSize > 0) raf.skipBytes(extSize)
            }

            while (raf.filePointer + 10 <= limit) {
                val fh = ByteArray(10)
                raf.readFully(fh)
                if (fh[0].toInt() == 0) break // padding
                val frameId = String(fh, 0, 4, StandardCharsets.ISO_8859_1)
                val frameSize = if (major == 4) syncSafeInt(fh, 4) else readIntBE(fh, 4)
                if (frameSize <= 0 || raf.filePointer + frameSize > limit) break

                when (frameId) {
                    "TIT2", "TPE1", "TALB", "TPE2" -> {
                        if (frameSize <= 16_384) {
                            val payload = ByteArray(frameSize)
                            raf.readFully(payload)
                            val text = decodeId3Text(payload)
                            when (frameId) {
                                "TIT2" -> if (title == null) title = text
                                "TPE1" -> if (artist == null) artist = text
                                "TALB" -> if (album == null) album = text
                                "TPE2" -> if (albumArtist == null) albumArtist = text
                            }
                        } else {
                            raf.skipBytes(frameSize)
                        }
                    }
                    "APIC" -> {
                        if (artwork == null && frameSize in 16..MAX_ARTWORK_BYTES) {
                            val payload = ByteArray(frameSize)
                            raf.readFully(payload)
                            artwork = parseId3Apic(payload)
                        } else {
                            raf.skipBytes(frameSize)
                        }
                    }
                    else -> raf.skipBytes(frameSize)
                }
            }
        }

        return PartialTags(
            title = title,
            artist = artist,
            album = album,
            albumArtist = albumArtist,
            format = "mp3",
            artworkBytes = artwork,
        )
    }

    private fun decodeId3Text(payload: ByteArray): String? {
        if (payload.size < 2) return null
        val encoding = payload[0].toInt() and 0xFF
        val bytes = payload.copyOfRange(1, payload.size)
        val raw = when (encoding) {
            0 -> String(bytes, StandardCharsets.ISO_8859_1)
            1 -> String(bytes, Charset.forName("UTF-16"))
            2 -> String(bytes, StandardCharsets.UTF_16BE)
            3 -> String(bytes, StandardCharsets.UTF_8)
            else -> String(bytes, StandardCharsets.UTF_8)
        }
        return raw.trim('\u0000', ' ', '\t', '\r', '\n').takeIf { it.isNotEmpty() }
    }

    private fun parseId3Apic(payload: ByteArray): ByteArray? {
        if (payload.size < 8) return null
        val encoding = payload[0].toInt() and 0xFF
        var pos = 1
        // MIME type (null-terminated ISO-8859-1)
        while (pos < payload.size && payload[pos].toInt() != 0) pos++
        pos++ // skip null
        if (pos >= payload.size) return null
        pos++ // skip picture type byte
        // Description (null-terminated according to encoding)
        if (encoding == 1 || encoding == 2) {
            while (pos + 1 < payload.size && !(payload[pos].toInt() == 0 && payload[pos + 1].toInt() == 0)) {
                pos += 2
            }
            pos += 2
        } else {
            while (pos < payload.size && payload[pos].toInt() != 0) pos++
            pos++
        }
        if (pos >= payload.size) return null
        return payload.copyOfRange(pos, payload.size)
    }

    private fun syncSafeInt(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0x7F) shl 21) or
            ((b[offset + 1].toInt() and 0x7F) shl 14) or
            ((b[offset + 2].toInt() and 0x7F) shl 7) or
            (b[offset + 3].toInt() and 0x7F)

    private fun readIntBE(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0xFF) shl 24) or
            ((b[offset + 1].toInt() and 0xFF) shl 16) or
            ((b[offset + 2].toInt() and 0xFF) shl 8) or
            (b[offset + 3].toInt() and 0xFF)

    // ── ffprobe / ffmpeg universal fallback ────────────────────────────────

    private fun readWithFfprobe(file: File): PartialTags? {
        val ffprobe = resolveBinary("ffprobe") ?: return null
        return try {
            val process = ProcessBuilder(
                ffprobe.absolutePath,
                "-v", "error",
                "-print_format", "json",
                "-show_format",
                "-show_streams",
                file.absolutePath,
            ).start()
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor()
            if (output.isBlank()) return null

            val root = json.parseToJsonElement(output).jsonObject
            val formatObj = root["format"]?.jsonObject
            val tags = mergeTags(formatObj?.get("tags")?.jsonObject)
            val streams = root["streams"]?.jsonArray.orEmpty().map { it.jsonObject }
            val audioStream = streams.firstOrNull { it["codec_type"]?.jsonPrimitive?.contentOrNull == "audio" }
            val streamTags = mergeTags(audioStream?.get("tags")?.jsonObject)
            val allTags = streamTags + tags // format tags win when both present

            val hasPic = streams.any { s ->
                s["disposition"]?.jsonObject?.get("attached_pic")?.jsonPrimitive?.intOrNull == 1
            }

            val durationMs = formatObj?.get("duration")?.jsonPrimitive?.doubleOrNull
                ?.let { (it * 1000.0).toLong() } ?: 0L
            val bitRateBps = audioStream?.get("bit_rate")?.jsonPrimitive?.intOrNull
                ?: formatObj?.get("bit_rate")?.jsonPrimitive?.intOrNull ?: 0

            PartialTags(
                title = allTags["title"],
                artist = allTags["artist"],
                album = allTags["album"],
                albumArtist = allTags["album_artist"] ?: allTags["albumartist"],
                durationMs = durationMs,
                format = audioStream?.get("codec_name")?.jsonPrimitive?.contentOrNull,
                bitrateKbps = bitRateBps / 1000,
                sampleRateHz = audioStream?.get("sample_rate")?.jsonPrimitive?.intOrNull,
                bitsPerSample = audioStream?.get("bits_per_raw_sample")?.jsonPrimitive?.intOrNull
                    ?.takeIf { it in 8..32 },
                hasAttachedPic = hasPic,
            )
        } catch (e: Exception) {
            Log.w(TAG, "ffprobe tag read failed for ${file.name}: ${e.message}")
            null
        }
    }

    private fun extractArtworkWithFfmpeg(file: File): ByteArray? {
        val ffmpeg = resolveBinary("ffmpeg") ?: return null
        return try {
            val process = ProcessBuilder(
                ffmpeg.absolutePath,
                "-v", "error",
                "-i", file.absolutePath,
                "-an",
                "-vcodec", "copy",
                "-f", "image2pipe",
                "-",
            ).start()
            val bytes = process.inputStream.readNBytes(MAX_ARTWORK_BYTES + 1)
            process.waitFor()
            bytes.takeIf { it.isNotEmpty() && it.size <= MAX_ARTWORK_BYTES }
        } catch (e: Exception) {
            Log.w(TAG, "ffmpeg artwork extraction failed for ${file.name}: ${e.message}")
            null
        }
    }

    private fun mergeTags(obj: JsonObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for ((k, v) in obj) {
            val value = v.jsonPrimitive.contentOrNull?.trim()
            if (!value.isNullOrEmpty()) map[k.lowercase()] = value
        }
        return map
    }

    private fun resolveBinary(baseName: String): File? {
        val isWindows = System.getProperty("os.name").lowercase().contains("windows")
        val exeName = if (isWindows) "$baseName.exe" else baseName
        val inBin = File(File(appPaths.filesDir, "bin"), exeName)
        if (inBin.exists() && inBin.canExecute()) return inBin
        val pathEnv = System.getenv("PATH").orEmpty()
        for (dir in pathEnv.split(File.pathSeparatorChar)) {
            if (dir.isBlank()) continue
            val candidate = File(dir, exeName)
            if (candidate.exists() && candidate.canExecute()) return candidate
        }
        return null
    }

    companion object {
        private const val TAG = "DesktopAudioTagReader"
        private const val MAX_METADATA_BLOCK_BYTES = 1 * 1024 * 1024
        private const val MAX_ARTWORK_BYTES = 5 * 1024 * 1024
    }
}
