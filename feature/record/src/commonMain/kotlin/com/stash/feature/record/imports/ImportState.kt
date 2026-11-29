package com.stash.feature.record.imports

import com.stash.feature.record.importer.ImportPreview
import com.stash.feature.record.importer.ImportProgress

/** Why an import came to nothing (service.ts `SpotifyState` error reasons, and [TOO_BIG], the app's own). */
enum class ImportFailure {
    NOT_EXPORT,
    NOTHING_NEW,
    UNREADABLE,
    STORAGE,
    TOO_BIG,
    OTHER;

    val unfinished: Boolean get() = this == UNREADABLE || this == STORAGE || this == TOO_BIG || this == OTHER
}

/** The import as the screens show it (service.ts `SpotifyState`). */
sealed interface ImportState {
    data object Idle : ImportState
    data class Working(val progress: ImportProgress, val saving: Boolean = false) : ImportState
    data class Preview(val preview: ImportPreview, val files: Int) : ImportState
    data class Failed(val reason: ImportFailure, val saving: Boolean = false) : ImportState
    data class Done(val listens: Int, val recordPlays: Int, val playlists: Int = 0, val likes: Int = 0) : ImportState

    val busy: Boolean get() = this is Working || this is Preview
}

/** Something to tell the person wherever they are (a toast). */
enum class ImportNote {
    NOT_AN_EXPORT,
    BUSY,
}
