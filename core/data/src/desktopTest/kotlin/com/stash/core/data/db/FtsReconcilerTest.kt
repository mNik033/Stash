package com.stash.core.data.db

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FtsReconcilerTest {

    private fun openInMemoryWithFts() = BundledSQLiteDriver().open(":memory:").apply {
        execSQL(
            """
            CREATE TABLE tracks (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL
            )
            """.trimIndent(),
        )
        execSQL(
            """
            CREATE VIRTUAL TABLE tracks_fts USING FTS4(
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                content=`tracks`
            )
            """.trimIndent(),
        )
        execSQL(
            """
            CREATE TRIGGER room_fts_content_sync_tracks_fts_BEFORE_UPDATE BEFORE UPDATE ON tracks BEGIN
                DELETE FROM tracks_fts WHERE docid=OLD.rowid;
            END
            """.trimIndent(),
        )
        execSQL(
            """
            CREATE TRIGGER room_fts_content_sync_tracks_fts_BEFORE_DELETE BEFORE DELETE ON tracks BEGIN
                DELETE FROM tracks_fts WHERE docid=OLD.rowid;
            END
            """.trimIndent(),
        )
        execSQL(
            """
            CREATE TRIGGER room_fts_content_sync_tracks_fts_AFTER_UPDATE AFTER UPDATE ON tracks BEGIN
                INSERT INTO tracks_fts(docid, title, artist, album) VALUES (NEW.rowid, NEW.title, NEW.artist, NEW.album);
            END
            """.trimIndent(),
        )
        execSQL(
            """
            CREATE TRIGGER room_fts_content_sync_tracks_fts_AFTER_INSERT AFTER INSERT ON tracks BEGIN
                INSERT INTO tracks_fts(docid, title, artist, album) VALUES (NEW.rowid, NEW.title, NEW.artist, NEW.album);
            END
            """.trimIndent(),
        )
    }

    @Test
    fun healthyIndexDoesNotRebuild() {
        openInMemoryWithFts().use { conn ->
            conn.execSQL("INSERT INTO tracks(title, artist, album) VALUES('Karma Police', 'Radiohead', 'OK Computer')")

            assertThat(reconcileFtsIfNeeded(conn)).isFalse()
        }
    }

    @Test
    fun missingFtsRowsTriggersRebuildAndRestoresSearch() {
        openInMemoryWithFts().use { conn ->
            // Simulate a migration inserting into tracks while triggers are dropped
            conn.execSQL("DROP TRIGGER room_fts_content_sync_tracks_fts_AFTER_INSERT")
            conn.execSQL("INSERT INTO tracks(title, artist, album) VALUES('Paranoid Android', 'Radiohead', 'OK Computer')")

            assertThat(reconcileFtsIfNeeded(conn)).isTrue()
            // Subsequent open should see a healthy index
            assertThat(reconcileFtsIfNeeded(conn)).isFalse()

            val found = conn.prepare("SELECT COUNT(*) FROM tracks_fts WHERE tracks_fts MATCH 'Paranoid'").use { stmt ->
                if (stmt.step()) stmt.getLong(0) else 0L
            }
            assertThat(found).isEqualTo(1L)
        }
    }

    @Test
    fun staleInvertedIndexWithMatchingRowCountTriggersRebuild() {
        openInMemoryWithFts().use { conn ->
            conn.execSQL("INSERT INTO tracks(title, artist, album) VALUES('Let Down', 'Radiohead', 'Old Album')")
            // Simulate v66->v67 updating album while FTS sync triggers are dropped
            conn.execSQL("DROP TRIGGER room_fts_content_sync_tracks_fts_BEFORE_UPDATE")
            conn.execSQL("DROP TRIGGER room_fts_content_sync_tracks_fts_AFTER_UPDATE")
            conn.execSQL("UPDATE tracks SET album = 'OK Computer' WHERE title = 'Let Down'")

            assertThat(reconcileFtsIfNeeded(conn)).isTrue()
            assertThat(reconcileFtsIfNeeded(conn)).isFalse()

            val matchesNewAlbum = conn.prepare("SELECT COUNT(*) FROM tracks_fts WHERE tracks_fts MATCH 'Computer'").use { stmt ->
                if (stmt.step()) stmt.getLong(0) else 0L
            }
            val matchesOldAlbum = conn.prepare("SELECT COUNT(*) FROM tracks_fts WHERE tracks_fts MATCH 'Old'").use { stmt ->
                if (stmt.step()) stmt.getLong(0) else 0L
            }
            assertThat(matchesNewAlbum).isEqualTo(1L)
            assertThat(matchesOldAlbum).isEqualTo(0L)
        }
    }
}
