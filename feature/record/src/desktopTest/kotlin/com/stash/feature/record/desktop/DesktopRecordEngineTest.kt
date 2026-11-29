package com.stash.feature.record.desktop

import com.google.common.truth.Truth.assertThat
import com.stash.feature.record.importer.ExportZip
import com.stash.feature.record.importer.ImportBudget
import com.stash.feature.record.importer.PickedFile
import com.stash.feature.record.importer.RecordArchiveStore
import com.stash.feature.record.importer.ArchiveListens
import com.stash.feature.record.importer.KeptPlay
import com.stash.feature.record.importer.SpotifyImporter
import com.stash.feature.record.archive.ArchivePlay
import com.stash.feature.record.mixes.EnglishMixWords
import com.stash.feature.record.mixes.HistoryMixes
import com.stash.feature.record.taste.Taste
import com.stash.feature.record.taste.TasteOptions
import com.stash.feature.record.taste.TastePlay
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DesktopRecordEngineTest {

    private class InMemoryArchiveStore : RecordArchiveStore {
        val rows = LinkedHashMap<String, ArchivePlay>()
        override suspend fun forEachPage(block: (List<KeptPlay>) -> Unit) {
            if (rows.isNotEmpty()) block(rows.values.map { KeptPlay(it.id, it.t, it.s, it.ms, it.f) })
        }
        override suspend fun apply(add: List<ArchivePlay>, drop: List<String>) {
            for (a in add) rows[a.id] = a
            for (d in drop) rows.remove(d)
        }
        override suspend fun count(): Int = rows.size
        override suspend fun listens(): ArchiveListens {
            val listens = rows.values.filter { it.ms >= 30_000L }
            return ArchiveListens(listens.size, 0, 0, listens.minOfOrNull { it.s }, listens.maxOfOrNull { it.s })
        }
        override suspend fun clear() { rows.clear() }
    }

    @Test
    fun `SpotifyImporter reads extended history zip and computes taste and history mixes`(): Unit = runBlocking {
        val tempDir = Files.createTempDirectory("stash_record_test").toFile()
        try {
            val zipFile = File(tempDir, "my_spotify_data.zip")
            val json = buildString {
                append("[")
                val tracks = listOf(
                    Triple("Reckoner", "Radiohead", "In Rainbows"),
                    Triple("Nude", "Radiohead", "In Rainbows"),
                    Triple("Weird Fishes/Arpeggi", "Radiohead", "In Rainbows"),
                    Triple("All I Need", "Radiohead", "In Rainbows"),
                    Triple("15 Step", "Radiohead", "In Rainbows"),
                    Triple("Bodysnatchers", "Radiohead", "In Rainbows"),
                    Triple("House of Cards", "Radiohead", "In Rainbows"),
                    Triple("Jigsaw Falling Into Place", "Radiohead", "In Rainbows"),
                )
                var first = true
                for (year in listOf(2022, 2023, 2024)) {
                    for ((idx, tr) in tracks.withIndex()) {
                        for (rep in 1..3) {
                            if (!first) append(",")
                            first = false
                            val day = (idx + 1).toString().padStart(2, '0')
                            val hour = (10 + rep).toString().padStart(2, '0')
                            append(
                                """{"ts":"$year-06-${day}T$hour:00:00Z","ms_played":240000,"master_metadata_track_name":"${tr.first}","master_metadata_album_artist_name":"${tr.second}","master_metadata_album_album_name":"${tr.third}","spotify_track_uri":"spotify:track:trk_${idx}"}""",
                            )
                        }
                    }
                }
                append("]")
            }
            ZipOutputStream(zipFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("Spotify Extended Streaming History/Streaming_History_Audio_2022-2024_0.json"))
                zos.write(json.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            val store = InMemoryArchiveStore()
            val scratch = File(tempDir, "scratch").apply { mkdirs() }
            val importer = SpotifyImporter(store, scratch, ZoneOffset.UTC)
            val now = 1_750_000_000_000L
            val prep = importer.prepare(listOf(PickedFile(zipFile.name, zipFile)), now = now)
            assertThat(prep.preview.extended).isTrue()
            assertThat(prep.preview.plays).isEqualTo(72)

            val commit = importer.commit(prep)
            assertThat(commit.listens).isEqualTo(72)
            assertThat(store.count()).isEqualTo(72)

            val tastePlays = store.rows.values.map { TastePlay(it.t, it.a, it.s, it.ms, it.f, it.al, it.sid) }
            val taste = Taste.compute(tastePlays, TasteOptions(now = now))
            assertThat(taste.plays).isEqualTo(72)
            assertThat(taste.topArtists.first().name).isEqualTo("Radiohead")

            val mixes = HistoryMixes.historyMixes(taste, have = null, w = EnglishMixWords)
            assertThat(mixes).isNotEmpty()
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
