package com.stash.feature.nowplaying.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.stash.core.data.db.entity.LyricsEntity
import com.stash.core.model.Track
import com.stash.core.ui.ambient.LocalAlbumChrome
import com.stash.core.ui.theme.LocalIsAmoledTheme
import com.stash.data.lyrics.source.LyricsCredits
import com.stash.data.lyrics.source.LyricsResult

/** Maps a live transient [LyricsResult] into [LyricsViewState] (preserving TTML & attribution). */
fun lyricsViewStateFromResult(result: LyricsResult?): LyricsViewState =
    lyricsViewStateForResult(result)

/** Maps a stored [LyricsEntity] into [LyricsViewState] (preserving TTML & attribution). */
fun lyricsViewStateFromEntity(entity: LyricsEntity?): LyricsViewState {
    if (entity == null) return LyricsViewState.None
    val credits = if (entity.creditUploaderName == null && entity.creditMakerName == null) {
        null
    } else {
        LyricsCredits(
            uploaderName = entity.creditUploaderName,
            uploaderUrl = entity.creditUploaderUrl,
            makerName = entity.creditMakerName,
            makerUrl = entity.creditMakerUrl,
        )
    }
    return lyricsViewStateForResult(
        LyricsResult(
            sourceId = entity.source.orEmpty(),
            plainText = entity.plainText,
            syncedLrc = entity.syncedLrc,
            instrumental = entity.instrumental,
            language = entity.language,
            sourceLyricsId = entity.sourceLyricsId,
            ttml = entity.ttml,
            credits = credits,
        ),
    )
}

/**
 * Shared ambient lyrics experience reusing Now Playing's [AmbientBackground],
 * [LyricsModeHeader], and [LyricsPane] (word-synced TTML sweep, distance blur,
 * Space Grotesk Bold typography, breathing interlude dots, and soft edge fades).
 */
@Composable
fun AmbientLyricsPanel(
    track: Track?,
    lyricsState: LyricsViewState,
    currentPositionMs: () -> Long,
    isPlaying: Boolean,
    playbackSpeed: Float = 1f,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    headerActions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    maxContentWidth: Dp = Dp.Unspecified,
    showSongInfo: Boolean = true,
    headerTitle: String? = null,
    fullAmbientBackground: Boolean = true,
) {
    val light = npIsLight()
    val amoled = LocalIsAmoledTheme.current
    val ink = npInk()
    val chrome = LocalAlbumChrome.current

    Box(modifier = modifier.fillMaxSize()) {
        if (fullAmbientBackground) {
            AmbientBackground(
                lightMode = light,
                amoledMode = amoled,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .drawBehind {
                        val center = Offset(size.width * 0.5f, size.height * 0.12f)
                        val radius = maxOf(size.width * 1.1f, size.height * 0.55f).coerceAtLeast(1f)
                        drawRect(
                            brush = Brush.radialGradient(
                                0f to chrome.dom.copy(alpha = if (light) 0.06f else 0.13f),
                                0.45f to chrome.vib.copy(alpha = if (light) 0.03f else 0.05f),
                                1f to Color.Transparent,
                                center = center,
                                radius = radius,
                            ),
                        )
                    },
            )
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .then(if (maxContentWidth != Dp.Unspecified) Modifier.widthIn(max = maxContentWidth) else Modifier)
                    .fillMaxSize(),
            ) {
                when {
                    showSongInfo -> {
                        LyricsModeHeader(
                            cover = {
                                val art = track?.albumArtPath ?: track?.albumArtUrl
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ink.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (art != null) {
                                        AsyncImage(
                                            model = art,
                                            contentDescription = track?.album ?: track?.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.MusicNote,
                                            contentDescription = null,
                                            tint = ink.copy(alpha = 0.7f),
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            },
                            title = track?.title ?: "No track playing",
                            artist = track?.artist ?: "Play a song to view lyrics",
                            ink = ink,
                            modifier = Modifier.padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                            actions = {
                                CompositionLocalProvider(LocalContentColor provides ink) {
                                    headerActions()
                                }
                            },
                        )
                    }
                    headerTitle != null -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 12.dp, top = 14.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ink,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CompositionLocalProvider(LocalContentColor provides ink) {
                                    headerActions()
                                }
                            }
                        }
                    }
                }

                LyricsPane(
                    state = lyricsState,
                    currentPositionMs = currentPositionMs,
                    isPlaying = isPlaying,
                    playbackSpeed = playbackSpeed,
                    onSeek = onSeek,
                    onRetry = onRetry,
                    ink = ink,
                    accent = { chrome.ink },
                    light = light,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
        }

        if (!showSongInfo && headerTitle == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalContentColor provides ink) {
                    headerActions()
                }
            }
        }
    }
}
