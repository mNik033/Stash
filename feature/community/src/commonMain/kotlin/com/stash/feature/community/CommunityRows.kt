package com.stash.feature.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.stash.core.model.community.CommunityPost
import com.stash.core.model.share.ShareConfig
import com.stash.core.ui.components.LocalAppSnackbar
import com.stash.core.ui.components.VotePill
import com.stash.core.ui.theme.StashTheme

/** Between the facts on one line: "Playlist · 42 songs". */
internal const val SEP = " · "

/**
 * One cover, or a 2×2 mosaic when there are four (spec 2026-09-26 §3). Only cover-host links are ever loaded.
 * The note sits underneath, so it shows while a cover loads or when its link is dead.
 */
@Composable
internal fun CoverArt(urls: List<String>, modifier: Modifier = Modifier, corner: Dp = 6.dp) {
    val safe = urls.filter(ShareConfig::isAllowedCover)
    Box(
        modifier.clip(RoundedCornerShape(corner)).background(StashTheme.extendedColors.glassBackground),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.MusicNote, contentDescription = null, tint = StashTheme.extendedColors.textTertiary)
        when {
            safe.size >= 4 -> Column(Modifier.fillMaxSize()) {
                for (pair in safe.take(4).chunked(2)) Row(Modifier.fillMaxWidth().weight(1f)) {
                    for (url in pair) AsyncImage(url, null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                }
            }
            safe.isNotEmpty() -> AsyncImage(safe.first(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/**
 * The rank column for a list whose ranks run up to [highest], one width for every row so the covers line up. A digit
 * is at most 0.65 em in Space Grotesk. It's in em of the rank's own style because Android scales large sp values less
 * than small ones, so a width in sp would stop growing before the 16sp numbers do.
 */
@Composable
internal fun rankWidthFor(highest: Int): Dp {
    val em = with(LocalDensity.current) { MaterialTheme.typography.titleMedium.fontSize.toDp() }
    return maxOf(22.dp, em * 0.7f * highest.toString().length)
}

/** A list row's cover: big enough to tell posts apart at a glance (was 46 dp). */
internal val RowCoverSize = 64.dp

/**
 * One post in a list (See all, a post's "More from Community"): the rank when it has one, the cover, then three
 * quiet lines (the title, what it is, who posted it and when) and the vote pill. On Your posts ([ownList]) the
 * third line is its age and how long it has left, and a post hidden by votes says so. Ages are counted to [now].
 */
@Composable
internal fun PostListRow(
    rank: Int?,
    rankWidth: Dp,
    post: CommunityPost,
    now: Long,
    onOpen: () -> Unit,
    onVote: (Int) -> Unit,
    ownList: Boolean = false,
    /** False drops the pill (a list where voting happens elsewhere, e.g. a post's "More from Community"). */
    showVotes: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (rank != null) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.width(rankWidth),
            )
        }
        CoverArt(post.coverUrls(), Modifier.size(RowCoverSize), corner = 8.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (post.mine && !ownList) YouTag()
            }
            Text(
                text = CommunityStrings.postFacts(post),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val spoken = CommunityStrings.posterLine(post, now, ownList, long = true)
            Text(
                text = CommunityStrings.posterLine(post, now, ownList),
                style = MaterialTheme.typography.bodySmall,
                color = StashTheme.extendedColors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { contentDescription = spoken },
            )
            if (post.hidden) {
                Text(CommunityStrings.HIDDEN, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
        }
        if (showVotes) VotePill(post.votePill(), onVote, compact = true)
    }
}

/** A small tag on your own post among everyone's: in the primary colour on the page, in [color] elsewhere (white on the hero). */
@Composable
internal fun YouTag(color: Color = MaterialTheme.colorScheme.primary) {
    Text(
        text = CommunityStrings.YOU,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .border(1.dp, color, RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

/** [note]'s line, for [CommunitySnackbar]. */
@Composable
internal fun voteNoteText(note: VoteNote?): String? = when (note) {
    VoteNote.LISTEN_FIRST -> CommunityStrings.LISTEN_FIRST_NOTE
    VoteNote.TRY_AGAIN -> CommunityStrings.VOTE_TRY_AGAIN
    null -> null
}

/**
 * Shows [message] once on the app's snackbar (above the bottom chrome), then clears it. Outside the scaffold
 * (a preview) it falls back to a toast. The snackbar shows from the scaffold's scope, so clearing the message
 * (which restarts this effect) never cuts it short.
 */
@Composable
internal fun CommunitySnackbar(message: String?, onShown: () -> Unit) {
    val snackbar = LocalAppSnackbar.current
    val toast = rememberPlatformToast()
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        if (snackbar != null) snackbar.show(message) else toast(message)
        shown()
    }
}
