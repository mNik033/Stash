package com.stash.feature.record.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stash.core.ui.ambient.LocalAlbumChrome
import com.stash.core.ui.components.BlurredCoverBackdrop
import com.stash.core.ui.components.CardRail
import com.stash.core.ui.components.HomeRailCardSize
import com.stash.core.ui.components.HomeRailCoverShape
import com.stash.core.ui.components.motion.pressScale
import com.stash.core.ui.theme.SpaceGrotesk
import com.stash.core.ui.theme.StashElevation
import com.stash.core.ui.theme.StashTheme
import com.stash.feature.record.card.RecordArtwork
import com.stash.feature.record.card.RecordCard
import com.stash.feature.record.card.SleeveTile
import com.stash.feature.record.mixes.HistoryMix
import com.stash.feature.record.mixes.MixTile
import com.stash.feature.record.mixes.TileCover
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

/**
 * Home's "Your record" hero card for Desktop: uses the shared animated vinyl [RecordArtwork]
 * and [BlurredCoverBackdrop]. Displays lifetime hours, plays, since year, and top artist
 * when history exists, or a "Press your record" Spotify/Last.fm import CTA otherwise.
 */
@Composable
fun DesktopYourRecordSection(
    onOpenRecord: () -> Unit,
    viewModel: DesktopRecordViewModel = LocalDesktopRecordViewModel.current,
) {
    val ui by viewModel.state.collectAsState()
    val snap = ui.snapshot ?: return
    val taste = snap.taste
    val chrome = LocalAlbumChrome.current
    val shape = MaterialTheme.shapes.large

    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .shadow(StashElevation.Hero, shape, clip = false)
                .clip(shape)
                .clickable(onClick = onOpenRecord),
        ) {
            val topArtist = taste?.topArtists?.firstOrNull()?.name
            val heroArt = topArtist?.let { snap.coverByArtist[it.trim().lowercase()] }
            BlurredCoverBackdrop(model = heroArt, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)))

            Row(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                val sleeveTiles = if (taste != null) {
                    taste.topArtists.take(4).map { a ->
                        SleeveTile(a.name, snap.coverByArtist[a.name.trim().lowercase()])
                    }
                } else {
                    null
                }
                RecordArtwork(sleeve = sleeveTiles, label = heroArt)

                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (taste != null) "YOUR RECORD" else "PRESS YOUR RECORD",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        letterSpacing = 1.2.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (taste != null) {
                        val hours = RecordCard.hours(taste.listenedMs)
                        val sinceYear = if (taste.first > 0L) Instant.ofEpochMilli(taste.first).atZone(ZoneOffset.UTC).year else null
                        Text(
                            text = "${RecordCard.count(hours, Locale.US)} hours",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = SpaceGrotesk,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                        )
                        Text(
                            text = buildString {
                                if (sinceYear != null) append("Since $sinceYear · ")
                                append("${RecordCard.count(taste.plays.toLong(), Locale.US)} plays")
                                if (topArtist != null) append(" · Top: $topArtist")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = "Your lifetime listening archive",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Bring your Spotify Extended History .zip or Last.fm scrobbles to unlock eras and History Mixes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.80f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.pickAndImportSpotifyZip() },
                            colors = ButtonDefaults.buttonColors(containerColor = chrome.accent, contentColor = chrome.onAccent),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Import Spotify .zip")
                        }
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open Your record",
                    tint = Color.White.copy(alpha = 0.85f),
                )
            }
        }
    }
}

/**
 * Home's "From your record" History Mixes horizontal rail for Desktop.
 */
@Composable
fun DesktopRecordMixesSection(
    onOpenMix: (String) -> Unit,
    onShowAll: () -> Unit,
    viewModel: DesktopRecordViewModel = LocalDesktopRecordViewModel.current,
) {
    val ui by viewModel.state.collectAsState()
    val snap = ui.snapshot ?: return
    if (snap.homeMixes.isEmpty()) return

    CardRail(
        title = "From your record",
        actionText = "Show all",
        onActionClick = onShowAll,
    ) {
        items(snap.homeMixes, key = { it.id }) { mix ->
            DesktopMixShelfCard(
                mix = mix,
                coverByArtist = snap.coverByArtist,
                onClick = { onOpenMix(mix.id) },
            )
        }
    }
}

@Composable
internal fun DesktopMixShelfCard(
    mix: HistoryMix,
    coverByArtist: Map<String, String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val tiles = remember(mix.id, mix.items, coverByArtist) {
        mix.items.take(8).map { item ->
            val url = item.lib?.art ?: coverByArtist[item.artist.trim().lowercase()]
            TileCover(url = url, seed = item.title)
        }.distinctBy { it.url ?: it.seed }.take(4)
    }
    Column(
        modifier
            .width(HomeRailCardSize)
            .pressScale(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        MixTile(
            tiles = tiles,
            seed = mix.title,
            modifier = Modifier
                .size(HomeRailCardSize)
                .clip(HomeRailCoverShape)
                .border(1.dp, StashTheme.extendedColors.glassBorder, HomeRailCoverShape),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = mix.title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = mix.sub.ifBlank { "${mix.items.size} songs" },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
