package com.stash.core.data.record

import com.stash.core.model.weblink.SongIdentity

/** A song of a Spotify export's playlist or library (stash-player `src/lib/spotify/export.ts` `ExportSong`). */
data class ExportSong(
    val title: String,
    val artist: String,
    val album: String? = null,
    /** Its 22-character Spotify track id, when the export names one. */
    val sid: String? = null,
    /** When it was added to its playlist (epoch ms), when the export says. */
    val addedAt: Long? = null,
)

/** A playlist of a Spotify export (export.ts `ExportPlaylist`): its songs, the episodes and audiobooks left out. */
data class ExportPlaylist(val name: String, val description: String? = null, val items: List<ExportSong>)

/** A playlist an import brings into the library, with [key], its place in the whole export ("Chill#1"). */
data class ChosenPlaylist(val key: String, val playlist: ExportPlaylist)

/** A playlist as [SpotifyLibraryImport.alreadyIn] reads it: its name and its songs' words (importer.ts `HavePlaylist`). */
class HavePlaylist(val name: String, val items: List<SongIdentity>)
