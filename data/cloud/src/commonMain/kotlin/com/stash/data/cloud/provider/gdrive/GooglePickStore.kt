package com.stash.data.cloud.provider.gdrive

/**
 * Google Drive files the user picked that the scan hasn't filed yet, per picks folder row.
 *
 * Only the not-yet-scanned ids live here: once a pick is a library song its `cloud_items` row is
 * the record (so a restored backup, which brings the rows but not this store, keeps its songs).
 * The provider prunes an id once it is scanned, gone, or turned out not to be audio.
 *
 * Suspending: the store is file I/O, kept off the main thread (Settings files a pick from there).
 */
interface GooglePickStore {
    suspend fun pending(folderId: Long): Set<String>
    suspend fun add(folderId: Long, ids: Collection<String>)
    suspend fun remove(folderId: Long, ids: Collection<String>)
    suspend fun clear(folderId: Long)
}
