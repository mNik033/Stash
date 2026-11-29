package com.stash.feature.record.mixes

import com.stash.feature.record.art.ArtSong
import com.stash.feature.record.art.ArtText
import com.stash.feature.record.art.RecordArt
import kotlinx.coroutines.CoroutineScope

internal suspend fun mixCovers(
    art: RecordArt,
    items: List<MixSong>,
    albums: Int,
    retry: CoroutineScope? = null,
    onBatch: (List<String?>) -> Unit = {},
): List<String?> {
    val own = items.map { it.lib?.art }
    val songs = items.map { ArtSong(title = it.title, artist = it.artist, album = it.album) }
    val keys = songs.map(ArtText::artKey)
    val asked = LinkedHashMap<String, ArtSong>()
    for (i in items.indices) {
        if (own[i] != null || keys[i] in asked) continue
        asked[keys[i]] = songs[i]
        if (asked.size >= albums) break
    }
    if (asked.isEmpty()) return own
    val order = asked.keys.toList()
    fun fill(urls: List<String?>): List<String?> {
        val byKey = order.indices.associate { order[it] to urls.getOrNull(it) }
        return items.indices.map { own[it] ?: byKey[keys[it]] }
    }
    return fill(art.covers(asked.values.toList(), retry) { onBatch(fill(it)) })
}
