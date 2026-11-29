package com.stash.core.data.db

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.stash.core.common.Log

private const val FTS_TAG = "FtsReconciler"

/**
 * Checks whether the `tracks_fts` FTS4 external-content search index is in sync with `tracks`
 * and rebuilds it if row counts diverge or SQLite's built-in FTS4 `integrity-check` reports
 * corruption / malformed inverted index.
 *
 * Safe to run in `RoomDatabase.Callback.onOpen`: when the index is healthy, no rows are
 * rewritten; any unexpected SQLite error is logged rather than crashing startup.
 *
 * @return `true` if a rebuild was performed, `false` otherwise.
 */
fun reconcileFtsIfNeeded(connection: SQLiteConnection): Boolean = try {
    val hasFts = connection.prepare(
        "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'tracks_fts'"
    ).use { it.step() }

    if (!hasFts) {
        false
    } else {
        val trackCount = queryLong(connection, "SELECT COUNT(*) FROM tracks")
        val ftsCount = runCatching {
            queryLong(connection, "SELECT COUNT(*) FROM tracks_fts_docsize")
        }.getOrElse { -1L }

        val countsMatch = ftsCount >= 0L && trackCount == ftsCount
        val integrityOk = if (countsMatch) {
            runCatching {
                connection.execSQL("INSERT INTO tracks_fts(tracks_fts) VALUES('integrity-check')")
            }.isSuccess
        } else {
            false
        }

        if (!countsMatch || !integrityOk) {
            Log.w(
                FTS_TAG,
                "tracks_fts out of sync (tracks=$trackCount, fts=$ftsCount, integrityOk=$integrityOk) — rebuilding search index",
            )
            connection.execSQL("INSERT INTO tracks_fts(tracks_fts) VALUES('rebuild')")
            Log.i(FTS_TAG, "tracks_fts search index rebuilt successfully")
            true
        } else {
            false
        }
    }
} catch (t: Throwable) {
    Log.w(FTS_TAG, "tracks_fts integrity reconciliation failed", t)
    false
}

private fun queryLong(connection: SQLiteConnection, sql: String): Long =
    connection.prepare(sql).use { stmt ->
        if (stmt.step()) stmt.getLong(0) else 0L
    }
