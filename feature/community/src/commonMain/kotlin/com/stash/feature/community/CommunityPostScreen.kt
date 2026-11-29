package com.stash.feature.community

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.core.model.community.CommunityPost
import com.stash.core.model.share.SharedTrack
import com.stash.core.ui.ambient.LocalAlbumChrome
import com.stash.core.ui.components.LocalAppSnackbar
import com.stash.core.ui.components.VotePill
import com.stash.core.ui.components.bottomChromePadding
import com.stash.core.ui.theme.StashTheme
import com.stash.feature.community.CommunityPostViewModel.UiState

/**
 * One post (spec 2026-09-26 §3), with a responsive header: full-width cover fading into the page on compact
 * screens, or side-by-side cover + metadata header on wide desktop windows.
 *
 *  - A playlist or mix: Play and Shuffle, Save a copy, then its songs as posted.
 *  - A song: Play (the song, then a radio grows from it) and Like; the artist's name opens their artist
 *    page; then "More from Community".
 */
@Composable
fun CommunityPostScreen(
    onBack: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenArtist: (id: String, name: String, avatarUrl: String?) -> Unit,
    viewModel: CommunityPostViewModel = communityPostViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val related by viewModel.related.collectAsStateWithLifecycle()
    val openingArtist by viewModel.openingArtist.collectAsStateWithLifecycle()
    val loaded = state as? UiState.Loaded
    val snackbar = LocalAppSnackbar.current
    val toast = rememberPlatformToast()
    val takenDown = CommunityStrings.TAKEN_DOWN
    // Saveable, so the dialog survives rotation.
    var confirmTakeDown by rememberSaveable { mutableStateOf(false) }
    CommunitySnackbar(loaded?.message, viewModel::messageShown)
    CommunitySnackbar(voteNoteText(loaded?.voteNote), viewModel::voteNoteShown)
    when (val s = state) {
        is UiState.Loaded -> PostBody(
            s = s,
            related = related,
            openingArtist = openingArtist,
            viewModel = viewModel,
            onBack = onBack,
            onOpenPlaylist = onOpenPlaylist,
            onOpenPost = onOpenPost,
            onOpenArtist = onOpenArtist,
            onTakeDown = { confirmTakeDown = true },
        )
        else -> Column(Modifier.fillMaxSize().statusBarsPadding()) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = CommunityStrings.BACK) }
            when (s) {
                UiState.Loading -> Centered { CircularProgressIndicator() }
                UiState.Gone -> Centered {
                    Text(CommunityStrings.POST_GONE, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
                is UiState.Failed -> Centered {
                    Text(s.message, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = viewModel::load) { Text(CommunityStrings.RETRY) }
                }
                is UiState.Loaded -> Unit
            }
        }
    }
    // Waits for the post: after the app is restored, the saved dialog can come back before it loads.
    if (confirmTakeDown && loaded != null) {
        AlertDialog(
            onDismissRequest = { confirmTakeDown = false },
            title = { Text(CommunityStrings.TAKE_DOWN_TITLE) },
            text = {
                // The Worker counts a post toward the daily two for 24 hours.
                val countsToday = System.currentTimeMillis() - loaded.post.createdAt < 86_400_000L
                Text(if (countsToday) CommunityStrings.TAKE_DOWN_BODY_TODAY else CommunityStrings.TAKE_DOWN_BODY)
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmTakeDown = false
                    viewModel.takeDown {
                        // On the app's snackbar, so it stays up over the screen Back lands on (a toast outside the scaffold).
                        snackbar?.show(takenDown) ?: toast(takenDown)
                        onBack()
                    }
                }) { Text(CommunityStrings.TAKE_DOWN) }
            },
            dismissButton = { TextButton(onClick = { confirmTakeDown = false }) { Text(CommunityStrings.CANCEL) } },
        )
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
private fun PostBody(
    s: UiState.Loaded,
    related: List<CommunityPost>,
    openingArtist: Boolean,
    viewModel: CommunityPostViewModel,
    onBack: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenArtist: (id: String, name: String, avatarUrl: String?) -> Unit,
    onTakeDown: () -> Unit,
) {
    val post = s.post
    val song = post.kind == "song"
    // Refreshed each time the screen resumes, so "Posted … ago" never freezes.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleResumeEffect(Unit) { now = System.currentTimeMillis(); onPauseOrDispose {} }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 760.dp
        LazyColumn(
            Modifier.widthIn(max = 1040.dp).fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomChromePadding(120.dp)),
        ) {
            item {
                if (wide) {
                    WidePostHeader(
                        s = s,
                        post = post,
                        song = song,
                        now = now,
                        openingArtist = openingArtist,
                        viewModel = viewModel,
                        onBack = onBack,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenArtist = onOpenArtist,
                        onTakeDown = onTakeDown,
                    )
                } else {
                    CompactPostHeader(
                        s = s,
                        post = post,
                        song = song,
                        now = now,
                        openingArtist = openingArtist,
                        viewModel = viewModel,
                        onBack = onBack,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenArtist = onOpenArtist,
                        onTakeDown = onTakeDown,
                    )
                }
            }
            if (!song) items(post.tracks) { Box(Modifier.padding(horizontal = 20.dp)) { SongLine(it) } }
            if (song && related.isNotEmpty()) {
                item {
                    Text(
                        CommunityStrings.MORE_FROM,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
                    )
                }
                items(related, key = { it.id }) { p ->
                    PostListRow(
                        rank = null,
                        rankWidth = 0.dp,
                        post = p,
                        now = now,
                        onOpen = { onOpenPost(p.id) },
                        onVote = {},
                        // Voted on from its own page: no arrows here that would do nothing.
                        showVotes = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun WidePostHeader(
    s: UiState.Loaded,
    post: CommunityPost,
    song: Boolean,
    now: Long,
    openingArtist: Boolean,
    viewModel: CommunityPostViewModel,
    onBack: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenArtist: (id: String, name: String, avatarUrl: String?) -> Unit,
    onTakeDown: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = CommunityStrings.BACK)
            }
            Spacer(Modifier.weight(1f))
            if (post.mine) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }, enabled = !s.busy) {
                        Icon(Icons.Default.MoreVert, contentDescription = CommunityStrings.MORE_OPTIONS)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(CommunityStrings.TAKE_DOWN_MENU) }, onClick = { menu = false; onTakeDown() })
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            CoverArt(post.coverUrls(), Modifier.size(220.dp), corner = 16.dp)
            Column(Modifier.weight(1f)) {
                PostMetaAndActions(
                    s = s,
                    post = post,
                    song = song,
                    now = now,
                    openingArtist = openingArtist,
                    viewModel = viewModel,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenArtist = onOpenArtist,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun CompactPostHeader(
    s: UiState.Loaded,
    post: CommunityPost,
    song: Boolean,
    now: Long,
    openingArtist: Boolean,
    viewModel: CommunityPostViewModel,
    onBack: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenArtist: (id: String, name: String, avatarUrl: String?) -> Unit,
    onTakeDown: () -> Unit,
) {
    // Back and ⋮ sit on the cover: a dark disc with a white glyph reads on a white cover too (the glass one vanished there).
    val overCover = Color.Black.copy(alpha = 0.4f)
    Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
        CoverArt(post.coverUrls(), Modifier.fillMaxSize(), corner = 0.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))),
        )
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 8.dp, top = 8.dp)
                .align(Alignment.TopStart)
                .size(48.dp)
                .background(overCover, CircleShape),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = CommunityStrings.BACK, tint = Color.White)
        }
        if (post.mine) {
            var menu by remember { mutableStateOf(false) }
            Box(
                Modifier
                    .statusBarsPadding()
                    .padding(end = 8.dp, top = 8.dp)
                    .align(Alignment.TopEnd),
            ) {
                // Off while an action runs: it would drop a take-down confirmed meanwhile.
                IconButton(
                    onClick = { menu = true },
                    enabled = !s.busy,
                    modifier = Modifier.size(48.dp).background(overCover, CircleShape),
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = CommunityStrings.MORE_OPTIONS, tint = Color.White)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(CommunityStrings.TAKE_DOWN_MENU) }, onClick = { menu = false; onTakeDown() })
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        PostMetaAndActions(
            s = s,
            post = post,
            song = song,
            now = now,
            openingArtist = openingArtist,
            viewModel = viewModel,
            onOpenPlaylist = onOpenPlaylist,
            onOpenArtist = onOpenArtist,
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PostMetaAndActions(
    s: UiState.Loaded,
    post: CommunityPost,
    song: Boolean,
    now: Long,
    openingArtist: Boolean,
    viewModel: CommunityPostViewModel,
    onOpenPlaylist: (Long) -> Unit,
    onOpenArtist: (id: String, name: String, avatarUrl: String?) -> Unit,
) {
    val glass = StashTheme.extendedColors.glassBackground
    val chrome = LocalAlbumChrome.current
    Text(
        post.title,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(4.dp))
    if (song) {
        // The artist opens their artist page (looked up by name; a spinner while it is).
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = !openingArtist) { viewModel.openArtist(onOpenArtist) }
                .padding(vertical = 4.dp),
        ) {
            Text(
                CommunityStrings.postHeadline(post),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (openingArtist) {
                Spacer(Modifier.width(8.dp))
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    } else {
        Text(
            CommunityStrings.postHeadline(post),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(10.dp))
    // Who posted it, and the votes.
    Row(verticalAlignment = Alignment.CenterVertically) {
        PosterInitial(post.name)
        Spacer(Modifier.width(8.dp))
        Text(
            CommunityStrings.postedBy(post.name, CommunityStrings.ageText(ageOf(post.createdAt, now), long = true)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        VotePill(post.votePill(), onVote = viewModel::vote)
    }
    Spacer(Modifier.height(14.dp))

    // -- Actions -------------------------------------------------------------
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = viewModel::play,
            enabled = !s.busy,
            // The album colour, as See all's Play all and a lit vote.
            colors = ButtonDefaults.buttonColors(containerColor = chrome.accent, contentColor = chrome.onAccent),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 12.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(CommunityStrings.PLAY)
        }
        if (song) {
            OutlinedButton(
                onClick = viewModel::like,
                enabled = !s.busy && !s.liked,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 12.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(if (s.liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (s.liked) CommunityStrings.LIKED else CommunityStrings.LIKE)
            }
        } else {
            OutlinedButton(
                onClick = viewModel::shuffle,
                enabled = !s.busy,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 12.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(CommunityStrings.SHUFFLE)
            }
            IconButton(
                onClick = { viewModel.saveCopy(onOpenPlaylist) },
                enabled = !s.busy,
                modifier = Modifier.size(48.dp).background(glass, RoundedCornerShape(12.dp)),
            ) {
                Icon(Icons.Default.LibraryAdd, contentDescription = CommunityStrings.SAVE_COPY, tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    // A 500-song Play or Save a copy can take seconds. Its space is kept, so the songs don't jump when it shows.
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(4.dp)) { if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth()) }
    if (!song) {
        Spacer(Modifier.height(8.dp))
        Text(
            CommunityStrings.asPosted(post.name),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The poster's initial in a small tinted circle. Silent to TalkBack: "Posted by" already names the person. */
@Composable
private fun PosterInitial(name: String) {
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        // A whole emoji, not half of one.
        val initial = name.take(if (name.firstOrNull()?.isHighSurrogate() == true) 2 else 1)
        Text(initial.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SongLine(t: SharedTrack) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CoverArt(listOfNotNull(t.artUrl), Modifier.size(40.dp), corner = 4.dp)
        Column(Modifier.weight(1f)) {
            Text(t.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                t.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
