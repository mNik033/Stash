package com.stash.feature.record.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stash.core.ui.ambient.LocalAlbumChrome
import com.stash.core.ui.components.LocalAppSnackbar
import com.stash.core.ui.components.bottomChromePadding
import com.stash.core.ui.theme.SpaceGrotesk
import com.stash.core.ui.theme.StashTheme
import com.stash.feature.record.card.RecordCard
import com.stash.feature.record.mixes.HistoryMix
import com.stash.feature.record.mixes.MixCover
import com.stash.feature.record.mixes.MixTile
import com.stash.feature.record.mixes.TileCover
import com.stash.feature.record.taste.SongStat
import com.stash.feature.record.taste.Taste
import com.stash.feature.record.taste.TopArtist
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

/**
 * Responsive Desktop "Your record" screen: Overview (stats, top artists, top songs, yearly bars)
 * + History Mixes adaptive grid + native Spotify .zip and Last.fm history importers.
 */
@Composable
fun DesktopRecordScreen(
    initialTab: Int = 0,
    onBack: () -> Unit,
    onOpenMix: (String) -> Unit,
    viewModel: DesktopRecordViewModel = LocalDesktopRecordViewModel.current,
) {
    val ui by viewModel.state.collectAsState()
    val snackbar = LocalAppSnackbar.current
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var showLastFmDialog by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(ui.message) {
        val msg = ui.message ?: return@LaunchedEffect
        snackbar?.show(msg)
        viewModel.clearMessage()
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 860.dp
        Column(Modifier.widthIn(max = 1140.dp).fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Your record",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { viewModel.pickAndImportSpotifyZip() },
                    enabled = !ui.importing,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Spotify .zip")
                }
                OutlinedButton(
                    onClick = { showLastFmDialog = true },
                    enabled = !ui.importing,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync Last.fm")
                }
                if ((ui.snapshot?.spotifyCount ?: 0) > 0 || (ui.snapshot?.lastfmCount ?: 0) > 0) {
                    IconButton(onClick = { confirmClear = true }, enabled = !ui.importing && !ui.busyAction) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Clear imported history")
                    }
                }
            }

            if (ui.importing) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Text(
                        text = ui.importStatus ?: "Importing…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }

            // Tabs + Source filter chips
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    modifier = Modifier.width(300.dp),
                    containerColor = MaterialTheme.colorScheme.background,
                ) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Overview") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("History Mixes") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (source in RecordSourceFilter.entries) {
                        FilterChip(
                            selected = ui.filter == source,
                            onClick = { viewModel.setFilter(source) },
                            label = { Text(source.label) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            val snap = ui.snapshot
            when {
                ui.loading && snap == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                snap?.taste == null -> {
                    EmptyRecordState(
                        onImportSpotify = { viewModel.pickAndImportSpotifyZip() },
                        onSyncLastFm = { showLastFmDialog = true },
                    )
                }
                selectedTab == 0 -> {
                    RecordOverviewTab(
                        taste = snap.taste,
                        snap = snap,
                        wide = wide,
                        onPlaySong = { s -> viewModel.playSong(s.title, s.artist, s.album) },
                    )
                }
                else -> {
                    RecordMixesGridTab(
                        mixes = snap.allMixes,
                        coverByArtist = snap.coverByArtist,
                        columns = if (wide) 5 else 3,
                        onOpenMix = onOpenMix,
                    )
                }
            }
        }
    }

    if (showLastFmDialog) {
        var username by remember { mutableStateOf(ui.snapshot?.lastFmUsername.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showLastFmDialog = false },
            title = { Text("Sync Last.fm scrobble history") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Import your full Last.fm scrobble archive into Your record.")
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Last.fm username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLastFmDialog = false
                        viewModel.importLastFm(username)
                    },
                    enabled = username.isNotBlank(),
                ) { Text("Sync") }
            },
            dismissButton = {
                TextButton(onClick = { showLastFmDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear imported history?") },
            text = { Text("Removes imported Spotify and Last.fm plays from Your record. Your Stash library and own listening history stay untouched.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; viewModel.clearImportedHistory() }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun EmptyRecordState(
    onImportSpotify: () -> Unit,
    onSyncLastFm: () -> Unit,
) {
    val ext = StashTheme.extendedColors
    val chrome = LocalAlbumChrome.current
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(ext.glassBackground)
                .border(1.dp, ext.glassBorder, RoundedCornerShape(20.dp))
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Press your listening record",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Import your Spotify Extended Streaming History (.zip) or sync your Last.fm scrobbles to explore your listening eras, yearly breakdowns, and personalized History Mixes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onImportSpotify,
                    colors = ButtonDefaults.buttonColors(containerColor = chrome.accent, contentColor = chrome.onAccent),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Import Spotify .zip")
                }
                OutlinedButton(onClick = onSyncLastFm, shape = RoundedCornerShape(12.dp)) {
                    Text("Sync Last.fm")
                }
            }
        }
    }
}

@Composable
private fun RecordOverviewTab(
    taste: Taste,
    snap: DesktopRecordSnapshot,
    wide: Boolean,
    onPlaySong: (SongStat) -> Unit,
) {
    val ext = StashTheme.extendedColors
    val hours = RecordCard.hours(taste.listenedMs)
    val firstYear = if (taste.first > 0L) Instant.ofEpochMilli(taste.first).atZone(ZoneOffset.UTC).year else null
    val lastYear = if (taste.last > 0L) Instant.ofEpochMilli(taste.last).atZone(ZoneOffset.UTC).year else null
    val span = if (firstYear != null && lastYear != null) {
        if (firstYear == lastYear) "$firstYear" else "$firstYear – $lastYear"
    } else "—"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Summary stat cards
        item(key = "stats") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Hours listened", RecordCard.count(hours, Locale.US), Modifier.weight(1f))
                StatTile("Total plays", RecordCard.count(taste.plays.toLong(), Locale.US), Modifier.weight(1f))
                StatTile("Artists", RecordCard.count(taste.artists.toLong(), Locale.US), Modifier.weight(1f))
                StatTile("Span", span, Modifier.weight(1f))
            }
        }

        // Source counts pill strip
        item(key = "sources") {
            Text(
                text = "Sources: Spotify ${RecordCard.count(snap.spotifyCount.toLong(), Locale.US)} · Last.fm ${RecordCard.count(snap.lastfmCount.toLong(), Locale.US)} · Stash ${RecordCard.count(snap.stashCount.toLong(), Locale.US)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Yearly listening bar chart
        if (taste.years.isNotEmpty()) {
            item(key = "years") {
                val maxMs = taste.years.maxOf { it.listenedMs }.coerceAtLeast(1L)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ext.glassBackground)
                        .border(1.dp, ext.glassBorder, RoundedCornerShape(16.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Listening by year", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    for (y in taste.years.sortedByDescending { it.year }) {
                        val frac = (y.listenedMs.toFloat() / maxMs.toFloat()).coerceIn(0.04f, 1f)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${y.year}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(52.dp))
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(frac)
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(LocalAlbumChrome.current.accent),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "${RecordCard.hours(y.listenedMs)}h · ${y.plays} plays",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(110.dp),
                            )
                        }
                    }
                }
            }
        }

        // Top Artists & Top Songs: side-by-side on wide screens, stacked on compact
        item(key = "tops") {
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TopArtistsCard(taste.topArtists.take(12), snap.coverByArtist, Modifier.weight(1f))
                    TopSongsCard(snap.topSongs.take(12), snap.coverByArtist, onPlaySong, Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TopArtistsCard(taste.topArtists.take(12), snap.coverByArtist, Modifier.fillMaxWidth())
                    TopSongsCard(snap.topSongs.take(12), snap.coverByArtist, onPlaySong, Modifier.fillMaxWidth())
                }
            }
        }

        item { Spacer(Modifier.height(bottomChromePadding(40.dp))) }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val ext = StashTheme.extendedColors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ext.glassBackground)
            .border(1.dp, ext.glassBorder, RoundedCornerShape(14.dp))
            .padding(16.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TopArtistsCard(
    artists: List<TopArtist>,
    coverByArtist: Map<String, String>,
    modifier: Modifier = Modifier,
) {
    val ext = StashTheme.extendedColors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ext.glassBackground)
            .border(1.dp, ext.glassBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Top artists", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        artists.forEachIndexed { idx, a ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(22.dp))
                MixCover(
                    url = coverByArtist[a.name.trim().lowercase()],
                    seed = a.name,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                )
                Column(Modifier.weight(1f)) {
                    Text(a.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${RecordCard.hours(a.listenedMs)} hours · ${a.plays} plays", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TopSongsCard(
    songs: List<SongStat>,
    coverByArtist: Map<String, String>,
    onPlaySong: (SongStat) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = StashTheme.extendedColors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ext.glassBackground)
            .border(1.dp, ext.glassBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Top songs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        songs.forEachIndexed { idx, s ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onPlaySong(s) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(22.dp))
                MixCover(
                    url = coverByArtist[s.artist.trim().lowercase()],
                    seed = s.title,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                )
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${s.artist} · ${s.plays} plays", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun RecordMixesGridTab(
    mixes: List<HistoryMix>,
    coverByArtist: Map<String, String>,
    columns: Int,
    onOpenMix: (String) -> Unit,
) {
    if (mixes.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                "Not enough listening history yet to generate History Mixes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val rows = remember(mixes, columns) { mixes.chunked(columns.coerceAtLeast(1)) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        items(rows) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (mix in row) {
                    DesktopMixShelfCard(
                        mix = mix,
                        coverByArtist = coverByArtist,
                        onClick = { onOpenMix(mix.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat((columns - row.size).coerceAtLeast(0)) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        item { Spacer(Modifier.height(bottomChromePadding(40.dp))) }
    }
}

/**
 * Responsive Desktop History Mix detail screen.
 */
@Composable
fun DesktopRecordMixScreen(
    mixId: String,
    onBack: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    viewModel: DesktopRecordViewModel = LocalDesktopRecordViewModel.current,
) {
    val ui by viewModel.state.collectAsState()
    val snackbar = LocalAppSnackbar.current
    val mix = remember(ui.snapshot, mixId) { viewModel.findMix(mixId) }
    val coverByArtist = ui.snapshot?.coverByArtist.orEmpty()
    val chrome = LocalAlbumChrome.current

    LaunchedEffect(ui.message) {
        val msg = ui.message ?: return@LaunchedEffect
        snackbar?.show(msg)
        viewModel.clearMessage()
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (mix == null) {
            Column(Modifier.widthIn(max = 960.dp).fillMaxSize().padding(20.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("This mix is no longer available.", style = MaterialTheme.typography.titleMedium)
                }
            }
            return@Box
        }

        val tiles = remember(mix.id, mix.items, coverByArtist) {
            mix.items.take(8).map { item ->
                TileCover(item.lib?.art ?: coverByArtist[item.artist.trim().lowercase()], item.title)
            }.distinctBy { it.url ?: it.seed }.take(4)
        }

        LazyColumn(
            modifier = Modifier.widthIn(max = 1040.dp).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "header") {
                Column(Modifier.fillMaxWidth()) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        MixTile(
                            tiles = tiles,
                            seed = mix.title,
                            modifier = Modifier.size(200.dp).clip(RoundedCornerShape(16.dp)),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                "MIX FROM YOUR RECORD",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 1.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                mix.title,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            if (mix.sub.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(mix.sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("${mix.items.size} songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { viewModel.playMix(mix, shuffle = false) },
                                    enabled = !ui.busyAction,
                                    colors = ButtonDefaults.buttonColors(containerColor = chrome.accent, contentColor = chrome.onAccent),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.playMix(mix, shuffle = true) },
                                    enabled = !ui.busyAction,
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.saveMixAsPlaylist(mix, onOpenPlaylist) },
                                    enabled = !ui.busyAction,
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save as playlist")
                                }
                            }
                        }
                    }
                    if (ui.busyAction) {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }

            itemsIndexed(mix.items, key = { idx, it -> "${it.key}_$idx" }) { idx, song ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.0f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.playSong(song.title, song.artist, song.album, song.lib?.trackId) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(28.dp))
                        MixCover(
                            url = song.lib?.art ?: coverByArtist[song.artist.trim().lowercase()],
                            seed = song.title,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(song.artist, song.album?.takeIf { it.isNotBlank() }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(bottomChromePadding(40.dp))) }
        }
    }
}
