package com.stash.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import com.stash.feature.library.AlbumDetailScreen
import com.stash.feature.library.ArtistDetailScreen
import com.stash.feature.library.LocalAlbumDetailViewModel
import com.stash.feature.library.LocalArtistDetailViewModel
import com.stash.feature.library.LocalPlaylistDetailViewModel
import com.stash.feature.library.PlaylistDetailScreen
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.stash.core.model.PlayerState
import com.stash.core.model.Playlist
import com.stash.core.model.PlaylistType
import com.stash.core.model.RepeatMode
import com.stash.core.model.Track
import com.stash.core.ui.ambient.LocalAlbumChrome
import com.stash.core.ui.ambient.ProvideAlbumColours
import com.stash.core.ui.theme.StashTheme
import com.stash.desktop.di.DesktopComponent
import com.stash.feature.home.HomeScreen
import com.stash.feature.home.LocalHomeViewModel
import com.stash.feature.home.LocalHomeShelvesViewModel
import com.stash.feature.home.StashWordmarkVector
import com.stash.feature.library.LibraryScreen
import com.stash.feature.library.LocalAllSongsViewModel
import com.stash.feature.library.LocalLibraryViewModel
import com.stash.feature.library.LocalShareMixViewModel
import com.stash.feature.search.LocalSearchViewModel
import com.stash.feature.search.SearchScreen
import com.stash.feature.sync.DownloadManagementScreen
import com.stash.feature.sync.FailedDownloadsScreen
import com.stash.feature.sync.FailedMatchesScreen
import com.stash.feature.sync.LocalDownloadManagementViewModel
import com.stash.feature.sync.LocalFailedDownloadsViewModel
import com.stash.feature.sync.LocalFailedMatchesViewModel
import com.stash.feature.sync.LocalSyncViewModel
import com.stash.feature.sync.SyncScreen
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import com.stash.data.ytmusic.model.AlbumSource
import com.stash.data.ytmusic.model.AlbumSummary
import com.stash.feature.search.AlbumDiscoveryScreen
import com.stash.feature.search.ArtistProfileScreen
import com.stash.feature.search.LocalAlbumDiscoveryViewModel
import com.stash.feature.search.LocalArtistProfileViewModel
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.unit.Dp
import com.stash.data.lyrics.LyricsRepository
import com.stash.data.lyrics.source.LyricsQuery
import com.stash.feature.nowplaying.ui.AmbientLyricsPanel
import com.stash.feature.nowplaying.ui.LyricsViewState
import com.stash.feature.nowplaying.ui.lyricsViewStateFromEntity
import com.stash.feature.nowplaying.ui.lyricsViewStateFromResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

enum class DesktopNavTab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Default.Home),
    Library("Library", Icons.Default.LibraryMusic),
    Search("Search", Icons.Default.Search),
    Sync("Sync", Icons.Default.Sync),
    Settings("Settings", Icons.Default.Settings),
}

sealed interface DesktopScreen {
    data object Home : DesktopScreen
    data object Library : DesktopScreen
    data object Search : DesktopScreen
    data object Sync : DesktopScreen
    data object Downloads : DesktopScreen
    data object FailedDownloads : DesktopScreen
    data object FailedMatches : DesktopScreen
    data object SyncHistory : DesktopScreen
    data class ManagePlaylists(val source: com.stash.feature.sync.SyncSource) : DesktopScreen
    data class MoodDetail(val params: String, val title: String) : DesktopScreen
    data object Settings : DesktopScreen
    data class PlaylistDetail(val playlistId: Long) : DesktopScreen
    data class AlbumDetail(
        val albumId: String,
        val albumName: String,
        val artUrl: String?,
        val artistName: String,
    ) : DesktopScreen
    data class ArtistDetail(val artistName: String) : DesktopScreen
    data class ArtistProfile(
        val artistId: String,
        val name: String,
        val avatarUrl: String?,
        val focusAlbum: String? = null,
    ) : DesktopScreen
    data class AlbumDiscovery(
        val browseId: String,
        val title: String,
        val artist: String,
        val thumbnailUrl: String?,
        val year: String?,
        val source: AlbumSource = AlbumSource.YOUTUBE,
        val qobuzTrackCount: Int? = null,
    ) : DesktopScreen
    data class MixBrowse(val rail: com.stash.feature.home.MixRail) : DesktopScreen
    data class PlaylistBrowse(val genre: String) : DesktopScreen
    data class MixBuilder(val recipeId: Long? = null) : DesktopScreen
    data class ListeningStats(val range: String? = null) : DesktopScreen
    data class ListeningHistory(val day: Long? = null) : DesktopScreen
    data class ListeningTop(val kind: String, val range: String) : DesktopScreen
    data class ListeningRecap(val kind: String, val year: Int, val month: Int, val source: String = "stash") : DesktopScreen
    data class Community(val mine: Boolean = false) : DesktopScreen
    data class CommunityPost(val postId: String) : DesktopScreen
    data class Record(val initialTab: Int = 0) : DesktopScreen
    data class RecordMix(val mixId: String) : DesktopScreen
}

@Composable
fun DesktopScaffold(
    component: DesktopComponent,
    modifier: Modifier = Modifier,
) {
    val backStack = remember { mutableStateListOf<DesktopScreen>(DesktopScreen.Home) }
    val forwardStack = remember { mutableStateListOf<DesktopScreen>() }
    val currentScreen = backStack.lastOrNull() ?: DesktopScreen.Home
    val pushScreen: (DesktopScreen) -> Unit = { screen ->
        if (backStack.lastOrNull() != screen) {
            backStack.add(screen)
            forwardStack.clear()
        }
    }
    val switchTab: (DesktopScreen) -> Unit = { target ->
        if (backStack.size != 1 || backStack.firstOrNull() != target) {
            backStack.clear()
            backStack.add(target)
            forwardStack.clear()
        }
    }
    val goBack: () -> Unit = {
        if (backStack.size > 1) {
            forwardStack.add(backStack.removeAt(backStack.lastIndex))
        }
    }
    val goForward: () -> Unit = {
        if (forwardStack.isNotEmpty()) {
            backStack.add(forwardStack.removeAt(forwardStack.lastIndex))
        }
    }
    var showLyricsPanel by remember { mutableStateOf(false) }
    var isLyricsExpanded by remember { mutableStateOf(false) }
    var showQueuePanel by remember { mutableStateOf(false) }
    var userCollapsedRail by remember { mutableStateOf<Boolean?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val albumColorSource = remember { component.albumColorSource() }
    val albumColors by albumColorSource.colors.collectAsState()
    val albumColoursFollowSong by albumColorSource.followSong.collectAsState()

    val allPlaylists by remember(component) {
        component.musicRepository().getAllPlaylists()
    }.collectAsState(initial = emptyList())
    val sidebarPlaylists = remember(allPlaylists) {
        allPlaylists
            .filter { it.isActive && !it.userHidden }
            .sortedWith(
                compareByDescending<Playlist> {
                    it.type == PlaylistType.LIKED_SONGS ||
                        it.type == PlaylistType.STASH_LIKED
                }
                    .thenByDescending { it.pinned }
                    .thenByDescending { it.dateAdded },
            )
    }
    val activePlaylistId = (currentScreen as? DesktopScreen.PlaylistDetail)?.playlistId

    val activeNavTab = when (currentScreen) {
        DesktopScreen.Home,
        is DesktopScreen.MixBrowse,
        is DesktopScreen.PlaylistBrowse,
        is DesktopScreen.ListeningStats,
        is DesktopScreen.ListeningHistory,
        is DesktopScreen.ListeningTop,
        is DesktopScreen.ListeningRecap,
        is DesktopScreen.Community,
        is DesktopScreen.CommunityPost,
        is DesktopScreen.Record,
        is DesktopScreen.RecordMix -> DesktopNavTab.Home
        DesktopScreen.Library,
        is DesktopScreen.PlaylistDetail,
        is DesktopScreen.AlbumDetail,
        is DesktopScreen.ArtistDetail,
        is DesktopScreen.MixBuilder -> DesktopNavTab.Library
        DesktopScreen.Search,
        is DesktopScreen.ArtistProfile,
        is DesktopScreen.AlbumDiscovery,
        is DesktopScreen.MoodDetail -> DesktopNavTab.Search
        DesktopScreen.Sync,
        DesktopScreen.Downloads,
        DesktopScreen.FailedDownloads,
        DesktopScreen.FailedMatches,
        DesktopScreen.SyncHistory,
        is DesktopScreen.ManagePlaylists -> DesktopNavTab.Sync
        DesktopScreen.Settings -> DesktopNavTab.Settings
    }

    val playerRepository = remember { component.playerRepository() }
    val playerState by playerRepository.playerState.collectAsState()
    val currentPositionState = playerRepository.currentPosition.collectAsState(initial = 0L)
    val currentPositionMs = currentPositionState.value
    val isConnected = remember { component.connectivity().isConnected() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(playerRepository) {
        playerRepository.userMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val appSnackbar = com.stash.core.ui.components.rememberAppSnackbar(snackbarHostState)
    val communityPosting = com.stash.feature.community.rememberCommunityPosting()

    // Wrap the entire Desktop app in ProvideAlbumColours + a root Surface so:
    //  1) LocalAlbumChrome & MaterialTheme accents match Android's dynamic album-art palette
    //     (and never fall back to Dark-only IdleChrome in Light theme);
    //  2) LocalContentColor is always MaterialTheme.colorScheme.onBackground instead of M3's
    //     default Color.Black (preventing dark text/icons on dark backgrounds across all screens).
    ProvideAlbumColours(albumColors, followSong = albumColoursFollowSong) {
    CompositionLocalProvider(
        com.stash.core.ui.components.LocalAppSnackbar provides appSnackbar,
        LocalLibraryViewModel provides remember { component.libraryViewModel() },
        LocalAllSongsViewModel provides remember { component.allSongsViewModel() },
        LocalSearchViewModel provides remember { component.searchViewModel() },
        com.stash.feature.search.LocalMoodBrowseViewModel provides remember { component.moodBrowseViewModel() },
        LocalSyncViewModel provides remember { component.syncViewModel() },
        LocalDownloadManagementViewModel provides remember { component.downloadManagementViewModel() },
        LocalFailedDownloadsViewModel provides remember { component.failedDownloadsViewModel() },
        LocalFailedMatchesViewModel provides remember { component.failedMatchesViewModel() },
        LocalShareMixViewModel provides remember { { playlistId -> component.shareMixViewModelFactory().create(playlistId) } },
        com.stash.feature.home.LocalPlaylistBrowseViewModelFactory provides remember { { genre -> component.playlistBrowseViewModel(genre) } },
        com.stash.feature.listening.LocalYourListeningViewModel provides remember { component.yourListeningViewModel() },
        com.stash.feature.listening.LocalLastFmPastRecapsViewModel provides remember { component.lastFmPastRecapsViewModel() },
        com.stash.feature.listening.LocalListeningToastHandler provides remember(snackbarHostState) {
            { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
        },
        com.stash.feature.community.LocalCommunityViewModel provides remember { component.communityViewModel() },
        com.stash.feature.community.LocalCommunityHostViewModel provides remember { component.communityHostViewModel() },
        com.stash.feature.community.LocalCommunityPickerViewModel provides remember { component.communityPickerViewModel() },
        com.stash.feature.community.LocalPostComposerViewModel provides remember { component.postComposerViewModel() },
        com.stash.feature.record.desktop.LocalDesktopRecordViewModel provides remember { component.desktopRecordViewModel() },
    ) {
        com.stash.feature.community.CommunityPostingHost(
            posting = communityPosting,
            onSeeMyPosts = { pushScreen(DesktopScreen.Community(mine = true)) },
        ) {
        Surface(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
        val hairline = StashTheme.extendedColors.glassBorder
        val panelShape = RoundedCornerShape(12.dp)
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                .onKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyUp) return@onKeyEvent false
                    when {
                        keyEvent.isAltPressed && keyEvent.key == Key.DirectionLeft -> {
                            goBack()
                            true
                        }
                        keyEvent.isAltPressed && keyEvent.key == Key.DirectionRight -> {
                            goForward()
                            true
                        }
                        keyEvent.key == Key.Escape -> when {
                            showLyricsPanel && isLyricsExpanded -> {
                                isLyricsExpanded = false
                                true
                            }
                            backStack.size > 1 -> {
                                goBack()
                                true
                            }
                            else -> false
                        }
                        keyEvent.key == Key.MediaPlayPause -> if (!com.sun.jna.Platform.isMac()) {
                            scope.launch {
                                if (playerState.isPlaying) playerRepository.pause() else playerRepository.play()
                            }
                            true
                        } else false
                        keyEvent.key == Key.MediaPlay -> if (!com.sun.jna.Platform.isMac()) {
                            scope.launch { playerRepository.play() }
                            true
                        } else false
                        keyEvent.key == Key.MediaPause || keyEvent.key == Key.MediaStop -> if (!com.sun.jna.Platform.isMac()) {
                            scope.launch { playerRepository.pause() }
                            true
                        } else false
                        keyEvent.key == Key.MediaNext -> if (!com.sun.jna.Platform.isMac()) {
                            scope.launch { playerRepository.skipNext() }
                            true
                        } else false
                        keyEvent.key == Key.MediaPrevious -> if (!com.sun.jna.Platform.isMac()) {
                            scope.launch { playerRepository.skipPrevious() }
                            true
                        } else false
                        else -> false
                    }
                },
        ) {
            // Main workspace (Navigation rail + Content stage + optional lyrics/queue panel)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val dockSidePanel = maxWidth >= 960.dp
                val isSideLyricsVisible = showLyricsPanel && !isLyricsExpanded
                val autoCollapse = maxWidth < 1050.dp || (dockSidePanel && (isSideLyricsVisible || showQueuePanel) && maxWidth < 1220.dp)
                val isRailCollapsed = userCollapsedRail ?: autoCollapse
                val railWidth by animateDpAsState(
                    targetValue = if (isRailCollapsed) 72.dp else 232.dp,
                    label = "railWidth",
                )
                val lyricsPanelWidth = if (maxWidth < 1100.dp) 340.dp else 400.dp
                val queuePanelWidth = if (maxWidth < 1050.dp) 310.dp else 350.dp
                val hasActiveSidePanel = isSideLyricsVisible || showQueuePanel

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // ── Left Navigation Rail ──────────────────────────────────────────
                    DesktopNavRail(
                        currentTab = activeNavTab,
                        isCollapsed = isRailCollapsed,
                        onToggleCollapse = { userCollapsedRail = !isRailCollapsed },
                        onTabSelected = { tab ->
                            val target = when (tab) {
                                DesktopNavTab.Home -> DesktopScreen.Home
                                DesktopNavTab.Library -> DesktopScreen.Library
                                DesktopNavTab.Search -> DesktopScreen.Search
                                DesktopNavTab.Sync -> DesktopScreen.Sync
                                DesktopNavTab.Settings -> DesktopScreen.Settings
                            }
                            switchTab(target)
                        },
                        canGoBack = backStack.size > 1,
                        canGoForward = forwardStack.isNotEmpty(),
                        onGoBack = goBack,
                        onGoForward = goForward,
                        playlists = sidebarPlaylists,
                        activePlaylistId = activePlaylistId,
                        onPlaylistSelected = { playlistId ->
                            pushScreen(DesktopScreen.PlaylistDetail(playlistId))
                        },
                        isConnected = isConnected,
                        modifier = Modifier.width(railWidth),
                    )

                    // ── Center Stage ──────────────────────────────────────────────────
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(panelShape)
                            .border(1.dp, hairline, panelShape),
                    ) {
                        when (val screen = currentScreen) {
                            DesktopScreen.Home -> {
                                val homeVm = remember { component.homeViewModel() }
                                val homeShelvesVm = remember { component.homeShelvesViewModel() }
                                CompositionLocalProvider(
                                    LocalHomeViewModel provides homeVm,
                                    LocalHomeShelvesViewModel provides homeShelvesVm,
                                ) {
                                    HomeScreen(
                                        viewModel = homeVm,
                                        shelvesViewModel = homeShelvesVm,
                                        onNavigateToPlaylist = { playlistId ->
                                            pushScreen(DesktopScreen.PlaylistDetail(playlistId))
                                        },
                                        onNavigateToAlbum = { album ->
                                            pushScreen(
                                                DesktopScreen.AlbumDiscovery(
                                                    browseId = album.id,
                                                    title = album.title,
                                                    artist = album.artist,
                                                    thumbnailUrl = album.thumbnailUrl,
                                                    year = album.year,
                                                    source = album.source,
                                                    qobuzTrackCount = null,
                                                ),
                                            )
                                        },
                                        onNavigateToLibrary = {
                                            switchTab(DesktopScreen.Library)
                                        },
                                        onNavigateToSettings = {
                                            pushScreen(DesktopScreen.Settings)
                                        },
                                        onSeeAllMixes = { rail ->
                                            pushScreen(DesktopScreen.MixBrowse(rail))
                                        },
                                        onSeeAllPlaylists = { genre ->
                                            pushScreen(DesktopScreen.PlaylistBrowse(genre))
                                        },
                                        onNavigateToMixBuilder = { recipeId ->
                                            pushScreen(DesktopScreen.MixBuilder(recipeId))
                                        },
                                        communitySection = {
                                            com.stash.feature.community.CommunitySection(
                                                onOpenPost = { postId ->
                                                    pushScreen(DesktopScreen.CommunityPost(postId))
                                                },
                                                onSeeAll = {
                                                    pushScreen(DesktopScreen.Community(mine = false))
                                                },
                                                onPost = communityPosting.pick,
                                            )
                                        },
                                        yourListeningSection = {
                                            com.stash.feature.listening.YourListeningSection(
                                                onOpenHistory = {
                                                    pushScreen(DesktopScreen.ListeningHistory())
                                                },
                                                onOpenStats = { range ->
                                                    pushScreen(DesktopScreen.ListeningStats(range))
                                                },
                                                onOpenTop = { kind, range ->
                                                    pushScreen(DesktopScreen.ListeningTop(kind, range))
                                                },
                                                onOpenRecap = { kind, year, month ->
                                                    pushScreen(DesktopScreen.ListeningRecap(kind, year, month))
                                                },
                                            )
                                        },
                                        yourRecordSection = {
                                            com.stash.feature.record.desktop.DesktopYourRecordSection(
                                                onOpenRecord = {
                                                    pushScreen(DesktopScreen.Record(initialTab = 0))
                                                },
                                            )
                                        },
                                        recordMixesSection = {
                                            com.stash.feature.record.desktop.DesktopRecordMixesSection(
                                                onOpenMix = { mixId ->
                                                    pushScreen(DesktopScreen.RecordMix(mixId))
                                                },
                                                onShowAll = {
                                                    pushScreen(DesktopScreen.Record(initialTab = 1))
                                                },
                                            )
                                        },
                                    )
                                }
                            }
                            DesktopScreen.Library -> {
                            LibraryScreen(
                                onNavigateToPlaylist = { playlistId ->
                                    pushScreen(DesktopScreen.PlaylistDetail(playlistId))
                                },
                                onNavigateToArtist = { artistName ->
                                    pushScreen(DesktopScreen.ArtistDetail(artistName))
                                },
                                onNavigateToRemoteAlbum = { albumId, name, artUrl, artistName ->
                                    pushScreen(
                                        DesktopScreen.AlbumDiscovery(
                                            browseId = albumId,
                                            title = name,
                                            artist = artistName,
                                            thumbnailUrl = artUrl,
                                            year = null,
                                        )
                                    )
                                },
                                onNavigateToSync = {
                                    switchTab(DesktopScreen.Sync)
                                },
                                onNavigateToSearch = {
                                    switchTab(DesktopScreen.Search)
                                },
                                onNavigateToAccounts = {
                                    switchTab(DesktopScreen.Settings)
                                },
                            )
                        }
                        is DesktopScreen.PlaylistDetail -> {
                            val playlistVm = remember(screen.playlistId) {
                                component.playlistDetailViewModelFactory().create(screen.playlistId)
                            }
                            DisposableEffect(playlistVm) {
                                onDispose { playlistVm.viewModelScope.cancel() }
                            }
                            CompositionLocalProvider(LocalPlaylistDetailViewModel provides playlistVm) {
                                PlaylistDetailScreen(
                                    onBack = {
                                        goBack()
                                    },
                                )
                            }
                        }
                        is DesktopScreen.AlbumDetail -> {
                            val albumDetailVm = remember(screen.albumName, screen.artistName) {
                                component.albumDetailViewModelFactory().create(
                                    albumName = screen.albumName,
                                    artistName = screen.artistName,
                                )
                            }
                            DisposableEffect(albumDetailVm) {
                                onDispose { albumDetailVm.viewModelScope.cancel() }
                            }
                            CompositionLocalProvider(LocalAlbumDetailViewModel provides albumDetailVm) {
                                AlbumDetailScreen(
                                    onBack = {
                                        goBack()
                                    },
                                )
                            }
                        }
                        is DesktopScreen.ArtistDetail -> {
                            val artistDetailVm = remember(screen.artistName) {
                                component.artistDetailViewModelFactory().create(screen.artistName)
                            }
                            DisposableEffect(artistDetailVm) {
                                onDispose { artistDetailVm.viewModelScope.cancel() }
                            }
                            CompositionLocalProvider(LocalArtistDetailViewModel provides artistDetailVm) {
                                ArtistDetailScreen(
                                    onBack = {
                                        goBack()
                                    },
                                )
                            }
                        }
                        DesktopScreen.Search -> {
                            SearchScreen(
                                onNavigateToArtist = { id, name, avatar ->
                                    pushScreen(
                                        DesktopScreen.ArtistProfile(
                                            artistId = id,
                                            name = name,
                                            avatarUrl = avatar,
                                        ),
                                    )
                                },
                                onNavigateToAlbum = { album ->
                                    pushScreen(
                                        DesktopScreen.AlbumDiscovery(
                                            browseId = album.id,
                                            title = album.title,
                                            artist = album.artist,
                                            thumbnailUrl = album.thumbnailUrl,
                                            year = album.year,
                                            source = album.source,
                                            qobuzTrackCount = album.trackCount,
                                        ),
                                    )
                                },
                                onOpenMood = { tile ->
                                    pushScreen(DesktopScreen.MoodDetail(params = tile.params, title = tile.title))
                                },
                            )
                        }
                        DesktopScreen.Sync -> {
                            SyncScreen(
                                onNavigateToFailedDownloads = {
                                    pushScreen(DesktopScreen.FailedDownloads)
                                },
                                onNavigateToFailedMatches = {
                                    pushScreen(DesktopScreen.FailedMatches)
                                },
                                onNavigateToAccounts = {
                                    pushScreen(DesktopScreen.Settings)
                                },
                                onManageSource = { source ->
                                    pushScreen(DesktopScreen.ManagePlaylists(source))
                                },
                                onOpenHistory = {
                                    pushScreen(DesktopScreen.SyncHistory)
                                },
                                onOpenPlaylist = { id ->
                                    pushScreen(DesktopScreen.PlaylistDetail(id))
                                },
                            )
                        }
                        DesktopScreen.SyncHistory -> {
                            com.stash.feature.sync.SyncHistoryScreen(
                                onBack = {
                                    goBack()
                                },
                                onNavigateToBlockedSongs = {
                                    pushScreen(DesktopScreen.Settings)
                                },
                                onNavigateToDownloads = {
                                    pushScreen(DesktopScreen.Downloads)
                                },
                                onManageSource = { source ->
                                    pushScreen(DesktopScreen.ManagePlaylists(source))
                                },
                            )
                        }
                        is DesktopScreen.ManagePlaylists -> {
                            com.stash.feature.sync.ManagePlaylistsScreen(
                                source = screen.source,
                                onBack = {
                                    goBack()
                                },
                                onOpenPlaylist = { id ->
                                    pushScreen(DesktopScreen.PlaylistDetail(id))
                                },
                            )
                        }
                        is DesktopScreen.MoodDetail -> {
                            val vm = remember(screen.params) {
                                component.moodViewModel(screen.params, screen.title)
                            }
                            CompositionLocalProvider(com.stash.feature.search.LocalMoodViewModel provides vm) {
                                com.stash.feature.search.MoodScreen(
                                    onBack = {
                                        goBack()
                                    },
                                    onOpenAlbum = { album ->
                                        pushScreen(
                                            DesktopScreen.AlbumDiscovery(
                                                browseId = album.id,
                                                title = album.title,
                                                artist = album.artist,
                                                thumbnailUrl = album.thumbnailUrl,
                                                year = album.year,
                                                source = album.source,
                                                qobuzTrackCount = album.trackCount,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                        DesktopScreen.Downloads -> {
                            DownloadManagementScreen(
                                onBack = {
                                    goBack()
                                },
                            )
                        }
                        DesktopScreen.FailedDownloads -> {
                            FailedDownloadsScreen(
                                onBack = {
                                    goBack()
                                },
                            )
                        }
                        DesktopScreen.FailedMatches -> {
                            FailedMatchesScreen(
                                onBack = {
                                    goBack()
                                },
                            )
                        }
                        DesktopScreen.Settings -> {
                            DesktopSettingsScreen(
                                component = component,
                            )
                        }
                        is DesktopScreen.ArtistProfile -> {
                            val vm = remember(screen.artistId) {
                                component.artistProfileViewModelFactory().create(
                                    artistId = screen.artistId,
                                    name = screen.name,
                                    avatarUrl = screen.avatarUrl,
                                    focusAlbum = screen.focusAlbum,
                                )
                            }
                            DisposableEffect(vm) {
                                onDispose { vm.viewModelScope.cancel() }
                            }
                            CompositionLocalProvider(
                                LocalArtistProfileViewModel provides vm,
                            ) {
                                ArtistProfileScreen(
                                    onBack = {
                                        goBack()
                                    },
                                    onNavigateToAlbum = { album ->
                                        pushScreen(
                                            DesktopScreen.AlbumDiscovery(
                                                browseId = album.id,
                                                title = album.title,
                                                artist = album.artist,
                                                thumbnailUrl = album.thumbnailUrl,
                                                year = album.year,
                                                source = album.source,
                                                qobuzTrackCount = album.trackCount,
                                            ),
                                        )
                                    },
                                    onNavigateToArtist = { id, name, avatar ->
                                        pushScreen(
                                            DesktopScreen.ArtistProfile(
                                                artistId = id,
                                                name = name,
                                                avatarUrl = avatar,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                        is DesktopScreen.AlbumDiscovery -> {
                            val vm = remember(screen.browseId, screen.source) {
                                component.albumDiscoveryViewModelFactory().create(
                                    browseId = screen.browseId,
                                    title = screen.title,
                                    artist = screen.artist,
                                    thumbnailUrl = screen.thumbnailUrl,
                                    year = screen.year,
                                    source = screen.source,
                                    qobuzTrackCount = screen.qobuzTrackCount,
                                )
                            }
                            DisposableEffect(vm) {
                                onDispose { vm.viewModelScope.cancel() }
                            }
                            CompositionLocalProvider(
                                LocalAlbumDiscoveryViewModel provides vm,
                            ) {
                                AlbumDiscoveryScreen(
                                    onBack = {
                                        goBack()
                                    },
                                    onNavigateToAlbum = { album ->
                                        pushScreen(
                                            DesktopScreen.AlbumDiscovery(
                                                browseId = album.id,
                                                title = album.title,
                                                artist = album.artist,
                                                thumbnailUrl = album.thumbnailUrl,
                                                year = album.year,
                                                source = album.source,
                                                qobuzTrackCount = album.trackCount,
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                        is DesktopScreen.MixBrowse -> {
                            val homeVm = remember { component.homeViewModel() }
                            com.stash.feature.home.MixBrowseScreen(
                                rail = screen.rail,
                                onBack = {
                                    goBack()
                                },
                                onOpenMix = { mixId ->
                                    pushScreen(DesktopScreen.PlaylistDetail(mixId))
                                },
                                viewModel = homeVm,
                            )
                        }
                        is DesktopScreen.PlaylistBrowse -> {
                            val playlistBrowseVm = remember(screen.genre) {
                                component.playlistBrowseViewModel(screen.genre)
                            }
                            com.stash.feature.home.PlaylistBrowseScreen(
                                onBack = {
                                    goBack()
                                },
                                onNavigateToAlbum = { album ->
                                    pushScreen(
                                        DesktopScreen.AlbumDiscovery(
                                            browseId = album.id,
                                            title = album.title,
                                            artist = album.artist,
                                            thumbnailUrl = album.thumbnailUrl,
                                            year = album.year,
                                            source = album.source,
                                            qobuzTrackCount = null,
                                        ),
                                    )
                                },
                                viewModel = playlistBrowseVm,
                            )
                        }
                        is DesktopScreen.MixBuilder -> {
                            val mixBuilderVm = remember(screen.recipeId) {
                                component.mixBuilderViewModel(screen.recipeId)
                            }
                            CompositionLocalProvider(com.stash.feature.library.LocalMixBuilderViewModel provides mixBuilderVm) {
                                com.stash.feature.library.mixbuilder.MixBuilderScreen(
                                    onBack = {
                                        goBack()
                                    },
                                )
                            }
                        }
                        is DesktopScreen.ListeningStats -> {
                            val statsVm = remember(screen.range) {
                                component.listeningViewModelFactory().createStats(screen.range)
                            }
                            DisposableEffect(statsVm) {
                                onDispose { statsVm.viewModelScope.cancel() }
                            }
                            CompositionLocalProvider(com.stash.feature.listening.LocalListeningStatsViewModel provides statsVm) {
                                com.stash.feature.listening.stats.ListeningStatsScreen(
                                    onBack = {
                                        goBack()
                                    },
                                    onOpenHistory = { day ->
                                        pushScreen(DesktopScreen.ListeningHistory(day))
                                    },
                                    onOpenTop = { kind, range ->
                                        pushScreen(DesktopScreen.ListeningTop(kind, range))
                                    },
                                    onOpenArtist = { artistName ->
                                        pushScreen(DesktopScreen.ArtistDetail(artistName))
                                    },
                                    onOpenAlbum = { album, artist ->
                                        pushScreen(DesktopScreen.AlbumDetail("", album, null, artist))
                                    },
                                    onOpenRecap = { kind, year, month ->
                                        pushScreen(DesktopScreen.ListeningRecap(kind, year, month, "stash"))
                                    },
                                    onOpenLastFmRecap = { kind, year, month ->
                                        pushScreen(DesktopScreen.ListeningRecap(kind, year, month, "lastfm"))
                                    },
                                )
                            }
                        }
                        is DesktopScreen.ListeningHistory -> {
                            val historyVm = remember(screen.day) {
                                component.listeningViewModelFactory().createHistory(screen.day)
                            }
                            DisposableEffect(historyVm) {
                                onDispose { historyVm.viewModelScope.cancel() }
                            }
                            CompositionLocalProvider(com.stash.feature.listening.LocalHistoryViewModel provides historyVm) {
                                com.stash.feature.listening.history.HistoryScreen(
                                    onBack = {
                                        goBack()
                                    },
                                )
                            }
                        }
                        is DesktopScreen.ListeningTop -> {
                            val topVm = remember(screen.kind, screen.range) {
                                component.listeningViewModelFactory().createTop(screen.kind, screen.range)
                            }
                            DisposableEffect(topVm) {
                                onDispose { topVm.viewModelScope.cancel() }
                            }
                            CompositionLocalProvider(com.stash.feature.listening.LocalTopViewModel provides topVm) {
                                com.stash.feature.listening.top.TopScreen(
                                    onBack = {
                                        goBack()
                                    },
                                    onOpenArtist = { artistName ->
                                        pushScreen(DesktopScreen.ArtistDetail(artistName))
                                    },
                                    onOpenAlbum = { album, artist ->
                                        pushScreen(DesktopScreen.AlbumDetail("", album, null, artist))
                                    },
                                )
                            }
                        }
                        is DesktopScreen.ListeningRecap -> {
                            val recapVm = remember(screen.kind, screen.year, screen.month, screen.source) {
                                component.listeningViewModelFactory().createRecap(
                                    kind = screen.kind,
                                    year = screen.year,
                                    month = screen.month,
                                    source = screen.source,
                                )
                            }
                            DisposableEffect(recapVm) {
                                onDispose { recapVm.viewModelScope.cancel() }
                            }
                            CompositionLocalProvider(com.stash.feature.listening.LocalRecapViewModel provides recapVm) {
                                com.stash.feature.listening.recap.RecapScreen(
                                    onClose = {
                                        goBack()
                                    },
                                    onOpenLastFmSettings = {
                                        pushScreen(DesktopScreen.Settings)
                                    },
                                )
                            }
                        }
                        is DesktopScreen.Community -> {
                            com.stash.feature.community.CommunityScreen(
                                mine = screen.mine,
                                onBack = {
                                    goBack()
                                },
                                onOpenPost = { postId ->
                                    pushScreen(DesktopScreen.CommunityPost(postId))
                                },
                                onPost = communityPosting.pick,
                            )
                        }
                        is DesktopScreen.CommunityPost -> {
                            val postVm = remember(screen.postId) {
                                component.communityPostViewModelFactory().create(screen.postId)
                            }
                            DisposableEffect(postVm) {
                                onDispose { postVm.viewModelScope.cancel() }
                            }
                            CompositionLocalProvider(com.stash.feature.community.LocalCommunityPostViewModel provides postVm) {
                                com.stash.feature.community.CommunityPostScreen(
                                    onBack = {
                                        goBack()
                                    },
                                    onOpenPlaylist = { playlistId ->
                                        pushScreen(DesktopScreen.PlaylistDetail(playlistId))
                                    },
                                    onOpenPost = { postId ->
                                        pushScreen(DesktopScreen.CommunityPost(postId))
                                    },
                                    onOpenArtist = { id, name, avatarUrl ->
                                        pushScreen(DesktopScreen.ArtistProfile(id, name, avatarUrl))
                                    },
                                )
                            }
                        }
                        is DesktopScreen.Record -> {
                            com.stash.feature.record.desktop.DesktopRecordScreen(
                                initialTab = screen.initialTab,
                                onBack = {
                                    goBack()
                                },
                                onOpenMix = { mixId ->
                                    pushScreen(DesktopScreen.RecordMix(mixId))
                                },
                            )
                        }
                        is DesktopScreen.RecordMix -> {
                            com.stash.feature.record.desktop.DesktopRecordMixScreen(
                                mixId = screen.mixId,
                                onBack = {
                                    goBack()
                                },
                                onOpenPlaylist = { playlistId ->
                                    pushScreen(DesktopScreen.PlaylistDetail(playlistId))
                                },
                            )
                        }
                    }
                }

                // ── Docked Side Panels (wide windows >= 960dp) ────────────────────
                if (dockSidePanel) {
                    AnimatedVisibility(
                        visible = isSideLyricsVisible,
                        enter = slideInHorizontally(initialOffsetX = { it }),
                        exit = slideOutHorizontally(targetOffsetX = { it }),
                    ) {
                        DesktopLyricsSidePanel(
                            currentTrack = playerState.currentTrack,
                            currentPositionMs = { currentPositionState.value },
                            isPlaying = playerState.isPlaying,
                            onSeek = { pos -> scope.launch { playerRepository.seekTo(pos) } },
                            lyricsRepository = remember { component.lyricsRepository() },
                            trackDao = component.database().trackDao(),
                            isExpanded = false,
                            onToggleExpand = { isLyricsExpanded = true },
                            onClose = {
                                showLyricsPanel = false
                                isLyricsExpanded = false
                            },
                            modifier = Modifier.width(lyricsPanelWidth),
                        )
                    }

                    AnimatedVisibility(
                        visible = showQueuePanel,
                        enter = slideInHorizontally(initialOffsetX = { it }),
                        exit = slideOutHorizontally(targetOffsetX = { it }),
                    ) {
                        DesktopQueueSidePanel(
                            queue = playerState.queue,
                            currentTrack = playerState.currentTrack,
                            isPlaying = playerState.isPlaying,
                            onTrackClick = { idx -> scope.launch { playerRepository.skipToQueueIndex(idx) } },
                            onRemoveTrack = { idx -> scope.launch { playerRepository.removeFromQueue(idx) } },
                            onClose = { showQueuePanel = false },
                            modifier = Modifier.width(queuePanelWidth),
                        )
                    }
                }
            }

            // ── Overlay Side Panels (compact/medium windows < 960dp) ──────────────
            if (!dockSidePanel) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = hasActiveSidePanel,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable {
                                showLyricsPanel = false
                                isLyricsExpanded = false
                                showQueuePanel = false
                            },
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = isSideLyricsVisible,
                    enter = slideInHorizontally(initialOffsetX = { it }),
                    exit = slideOutHorizontally(targetOffsetX = { it }),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = 8.dp, end = 8.dp),
                ) {
                    DesktopLyricsSidePanel(
                        currentTrack = playerState.currentTrack,
                        currentPositionMs = { currentPositionState.value },
                        isPlaying = playerState.isPlaying,
                        onSeek = { pos -> scope.launch { playerRepository.seekTo(pos) } },
                        lyricsRepository = remember { component.lyricsRepository() },
                        trackDao = component.database().trackDao(),
                        isExpanded = false,
                        onToggleExpand = { isLyricsExpanded = true },
                        onClose = {
                            showLyricsPanel = false
                            isLyricsExpanded = false
                        },
                        modifier = Modifier.width(lyricsPanelWidth.coerceAtMost(maxWidth - 48.dp)),
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = showQueuePanel,
                    enter = slideInHorizontally(initialOffsetX = { it }),
                    exit = slideOutHorizontally(targetOffsetX = { it }),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = 8.dp, end = 8.dp),
                ) {
                    DesktopQueueSidePanel(
                        queue = playerState.queue,
                        currentTrack = playerState.currentTrack,
                        isPlaying = playerState.isPlaying,
                        onTrackClick = { idx -> scope.launch { playerRepository.skipToQueueIndex(idx) } },
                        onRemoveTrack = { idx -> scope.launch { playerRepository.removeFromQueue(idx) } },
                        onClose = { showQueuePanel = false },
                        modifier = Modifier.width(queuePanelWidth.coerceAtMost(maxWidth - 48.dp)),
                    )
                }
            }

            // ── Full-Stage Ambient Lyrics Mode ────────────────────────────────────
            androidx.compose.animation.AnimatedVisibility(
                visible = showLyricsPanel && isLyricsExpanded,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                DesktopLyricsSidePanel(
                    currentTrack = playerState.currentTrack,
                    currentPositionMs = { currentPositionState.value },
                    isPlaying = playerState.isPlaying,
                    onSeek = { pos -> scope.launch { playerRepository.seekTo(pos) } },
                    lyricsRepository = remember { component.lyricsRepository() },
                    trackDao = component.database().trackDao(),
                    isExpanded = true,
                    onToggleExpand = { isLyricsExpanded = false },
                    onClose = {
                        showLyricsPanel = false
                        isLyricsExpanded = false
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 8.dp, top = 8.dp, end = 8.dp),
                )
            }
        }

            // ── Persistent Bottom Player Bar ──────────────────────────────────────
            DesktopBottomPlayerBar(
                playerState = playerState,
                currentPositionMs = currentPositionMs,
                onPlay = { scope.launch { playerRepository.play() } },
                onPause = { scope.launch { playerRepository.pause() } },
                onSkipNext = { scope.launch { playerRepository.skipNext() } },
                onSkipPrevious = { scope.launch { playerRepository.skipPrevious() } },
                onSeekTo = { pos -> scope.launch { playerRepository.seekTo(pos) } },
                onToggleShuffle = { scope.launch { playerRepository.toggleShuffle() } },
                onCycleRepeat = { scope.launch { playerRepository.cycleRepeatMode() } },
                onSetVolume = { vol -> playerRepository.setVolume(vol) },
                showLyrics = showLyricsPanel,
                onToggleLyrics = {
                    if (showLyricsPanel) {
                        showLyricsPanel = false
                        isLyricsExpanded = false
                    } else {
                        showLyricsPanel = true
                        showQueuePanel = false
                    }
                },
                showQueue = showQueuePanel,
                onToggleQueue = {
                    showQueuePanel = !showQueuePanel
                    if (showQueuePanel) {
                        showLyricsPanel = false
                        isLyricsExpanded = false
                    }
                },
                onToggleLike = {
                    val track = playerState.currentTrack ?: return@DesktopBottomPlayerBar
                    val isCurrentlyLiked = track.stashLikedAt != null
                    val newLikedAt = if (isCurrentlyLiked) null else System.currentTimeMillis()
                    scope.launch(Dispatchers.IO) {
                        try {
                            val persistedId = component.musicRepository().ensureTrackPersisted(track)
                            if (persistedId > 0L) {
                                val dao = component.database().trackDao()
                                if (isCurrentlyLiked) {
                                    dao.clearStashLiked(persistedId)
                                } else {
                                    dao.markStashLiked(persistedId, newLikedAt ?: System.currentTimeMillis())
                                }
                            }
                        } catch (e: Exception) {
                            com.stash.core.common.Log.w("DesktopScaffold", "onToggleLike failed", e)
                        }
                    }
                    val updated = track.copy(stashLikedAt = newLikedAt)
                    playerRepository.updateCurrentTrack(updated)
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            if (newLikedAt != null) "Added to Liked Songs" else "Removed from Liked Songs"
                        )
                    }
                },
                onNavigateToAlbum = { album, artist ->
                    pushScreen(
                        DesktopScreen.AlbumDetail(
                            albumId = "",
                            albumName = album,
                            artUrl = playerState.currentTrack?.albumArtPath ?: playerState.currentTrack?.albumArtUrl,
                            artistName = artist,
                        )
                    )
                },
                onNavigateToArtist = { artist ->
                    pushScreen(DesktopScreen.ArtistDetail(artist))
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 96.dp),
        )
        }
        }
    }
    }
    }
}

@Composable
private fun DesktopNavRail(
    currentTab: DesktopNavTab,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onTabSelected: (DesktopNavTab) -> Unit,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    playlists: List<Playlist>,
    activePlaylistId: Long?,
    onPlaylistSelected: (Long) -> Unit,
    isConnected: Boolean,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalAlbumChrome.current
    val extendedColors = StashTheme.extendedColors
    val hairline = extendedColors.glassBorder
    val wordmarkPainter = rememberVectorPainter(StashWordmarkVector)
    val panelShape = RoundedCornerShape(12.dp)

    Surface(
        modifier = modifier.fillMaxHeight(),
        shape = panelShape,
        border = BorderStroke(1.dp, hairline),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isCollapsed) 10.dp else 14.dp, vertical = 14.dp),
            horizontalAlignment = if (isCollapsed) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            // Brand Header + History + Collapse Toggle (authentic Stash wordmark, album-tinted like Android)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCollapsed) 0.dp else 6.dp, vertical = 4.dp),
            ) {
                if (!isCollapsed) {
                    Spacer(
                        modifier = Modifier
                            .height(24.dp)
                            .aspectRatio(wordmarkPainter.intrinsicSize.width / wordmarkPainter.intrinsicSize.height)
                            .drawBehind {
                                with(wordmarkPainter) { draw(size, colorFilter = ColorFilter.tint(chrome.wordmark)) }
                            },
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (!isCollapsed) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(extendedColors.glassBackground)
                                .then(
                                    if (canGoBack) Modifier.pointerHoverIcon(PointerIcon.Hand)
                                    else Modifier,
                                )
                                .clickable(enabled = canGoBack, onClick = onGoBack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (canGoBack) 1f else 0.35f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(extendedColors.glassBackground)
                                .then(
                                    if (canGoForward) Modifier.pointerHoverIcon(PointerIcon.Hand)
                                    else Modifier,
                                )
                                .clickable(enabled = canGoForward, onClick = onGoForward),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Forward",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (canGoForward) 1f else 0.35f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleCollapse,
                        modifier = Modifier
                            .size(28.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(
                            imageVector = if (isCollapsed) Icons.Default.Menu else Icons.AutoMirrored.Filled.MenuOpen,
                            contentDescription = if (isCollapsed) "Expand sidebar" else "Collapse sidebar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))

            // Navigation Items — Android StashNavigationBar pill language with dynamic chrome.selectedTab
            val selectedInk = chrome.selectedTab
            DesktopNavTab.entries.forEach { tab ->
                val isSelected = currentTab == tab
                val interactionSource = remember { MutableInteractionSource() }
                val isHovered by interactionSource.collectIsHoveredAsState()
                val bg = when {
                    isSelected -> selectedInk.copy(alpha = 0.16f)
                    isHovered -> extendedColors.glassBackground
                    else -> Color.Transparent
                }
                val contentColor = when {
                    isSelected -> selectedInk
                    isHovered -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .hoverable(interactionSource)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onTabSelected(tab) }
                        .padding(horizontal = if (isCollapsed) 8.dp else 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp),
                    )
                    if (!isCollapsed) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Quick-Access Library Playlists (inspired by Spotify Desktop sidebar, faithful to Stash)
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 1.dp, color = hairline)
            Spacer(modifier = Modifier.height(8.dp))

            if (playlists.isNotEmpty()) {
                if (!isCollapsed) {
                    Text(
                        text = "YOUR LIBRARY",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        val isActivePlaylist = playlist.id == activePlaylistId
                        val rowInteraction = remember(playlist.id) { MutableInteractionSource() }
                        val isRowHovered by rowInteraction.collectIsHoveredAsState()
                        val isLikedPlaylist = playlist.type == PlaylistType.LIKED_SONGS ||
                            playlist.type == PlaylistType.STASH_LIKED

                        if (isCollapsed) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .then(
                                            when {
                                                isActivePlaylist -> Modifier.border(1.5.dp, selectedInk, RoundedCornerShape(8.dp))
                                                isRowHovered -> Modifier.border(1.dp, extendedColors.glassBorderBright, RoundedCornerShape(8.dp))
                                                else -> Modifier
                                            },
                                        )
                                        .background(
                                            if (isLikedPlaylist && playlist.artUrl == null) {
                                                selectedInk.copy(alpha = 0.22f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                        )
                                        .hoverable(rowInteraction)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable { onPlaylistSelected(playlist.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (playlist.artUrl != null) {
                                        AsyncImage(
                                            model = playlist.artUrl,
                                            contentDescription = playlist.name,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isLikedPlaylist) Icons.Default.Favorite else Icons.Default.MusicNote,
                                            contentDescription = playlist.name,
                                            tint = if (isLikedPlaylist) selectedInk else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            isActivePlaylist -> selectedInk.copy(alpha = 0.16f)
                                            isRowHovered -> extendedColors.glassBackground
                                            else -> Color.Transparent
                                        },
                                    )
                                    .hoverable(rowInteraction)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { onPlaylistSelected(playlist.id) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (isLikedPlaylist && playlist.artUrl == null) {
                                                selectedInk.copy(alpha = 0.22f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (playlist.artUrl != null) {
                                        AsyncImage(
                                            model = playlist.artUrl,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isLikedPlaylist) Icons.Default.Favorite else Icons.Default.MusicNote,
                                            contentDescription = null,
                                            tint = if (isLikedPlaylist) selectedInk else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isActivePlaylist) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isActivePlaylist) selectedInk else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${playlist.trackCount} track${if (playlist.trackCount != 1) "s" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Bottom Rail Status
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isCollapsed) Arrangement.Center else Arrangement.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = if (isConnected) Icons.Default.Wifi else Icons.Default.WifiOff,
                    contentDescription = if (isConnected) "Online" else "Offline",
                    tint = if (isConnected) extendedColors.success else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(14.dp),
                )
                if (!isCollapsed) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isConnected) "Online" else "Offline",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopBottomPlayerBar(
    playerState: PlayerState,
    currentPositionMs: Long,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetVolume: (Float) -> Unit,
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    showQueue: Boolean,
    onToggleQueue: () -> Unit,
    onToggleLike: () -> Unit,
    onNavigateToAlbum: (albumName: String, artistName: String) -> Unit,
    onNavigateToArtist: (artistName: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalAlbumChrome.current
    val hairline = StashTheme.extendedColors.glassBorder
    val track = playerState.currentTrack
    val durationMs = (playerState.durationMs.takeIf { it > 0 } ?: track?.durationMs ?: 0L).coerceAtLeast(0L)
    val progress = if (durationMs > 0) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val displayProgress = if (isDraggingSlider) dragProgress else progress
    val displayPos = if (isDraggingSlider) (dragProgress * durationMs).toLong() else currentPositionMs

    var volume by remember { mutableFloatStateOf(0.85f) }
    var isMuted by remember { mutableStateOf(false) }
    var showSignalPath by remember { mutableStateOf(false) }

    val qualityLabel = when (val fmt = track?.fileFormat?.lowercase()) {
        "flac" -> {
            val depth = track.bitsPerSample
            val rateKhz = track.sampleRateHz?.let { it / 1000 }
            if (depth != null && rateKhz != null) "FLAC $depth/${rateKhz}kHz"
            else if (rateKhz != null) "FLAC ${rateKhz}kHz"
            else "FLAC Lossless"
        }
        "wav" -> "WAV Lossless"
        "alac" -> "ALAC Lossless"
        "opus" -> if (track.qualityKbps > 0) "Opus ${track.qualityKbps}k" else "Opus"
        "mp3" -> if (track.qualityKbps > 0) "MP3 ${track.qualityKbps}k" else "MP3"
        "m4a", "aac" -> if (track.qualityKbps > 0) "AAC ${track.qualityKbps}k" else "AAC"
        "ogg" -> if (track.qualityKbps > 0) "OGG ${track.qualityKbps}k" else "OGG"
        else -> if (track?.isDownloaded == true) fmt?.uppercase() ?: "Local" else "Stream"
    }

    val originLabel = when (track?.streamOrigin?.lowercase()) {
        "qbdlx", "qbdlx_qobuz" -> "Qobuz"
        "tidal", "tidal_bitchord" -> "Tidal"
        "jiosaavn" -> "JioSaavn"
        "youtube" -> "YT"
        "local" -> "Local"
        else -> if (track?.isDownloaded == true) "Local" else null
    }
    val fullBadgeText = if (originLabel != null) "$qualityLabel · $originLabel" else qualityLabel

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompact = maxWidth < 780.dp
            val isExpanded = maxWidth >= 1060.dp
            val barHeight = if (isCompact) 74.dp else 92.dp

            Column(modifier = Modifier.fillMaxWidth()) {
                // Compact mode gets Android MiniPlayer's 2dp album-accent progress line along the top edge
                if (isCompact) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .drawBehind {
                                drawRect(color = hairline)
                                drawRect(
                                    color = chrome.accent,
                                    size = Size(size.width * displayProgress, size.height),
                                )
                            },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .padding(horizontal = if (isCompact) 12.dp else 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 16.dp),
                ) {
                    // ── Left: Track Details ──────────────────────────────────────
                    Row(
                        modifier = if (isCompact) Modifier.weight(1f) else Modifier.weight(0.27f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val artSize = if (isCompact) 46.dp else 54.dp
                        Box(
                            modifier = Modifier
                                .size(artSize)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(enabled = !track?.album.isNullOrBlank()) {
                                    track?.album?.let { album -> onNavigateToAlbum(album, track.artist) }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            val artUrl = track?.albumArtPath ?: track?.albumArtUrl
                            if (artUrl != null) {
                                AsyncImage(
                                    model = artUrl,
                                    contentDescription = track?.album ?: "Album Artwork",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track?.title ?: "No Track Playing",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable(enabled = !track?.album.isNullOrBlank()) {
                                    track?.album?.let { album -> onNavigateToAlbum(album, track.artist) }
                                },
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = track?.artist ?: "Select a song from Library or Search",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable(enabled = !track?.artist.isNullOrBlank()) {
                                    track?.artist?.let { artist -> onNavigateToArtist(artist) }
                                },
                            )
                        }
                        if (!isCompact) {
                            IconButton(onClick = onToggleLike, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = if (track?.stashLikedAt != null) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Like",
                                    tint = if (track?.stashLikedAt != null) chrome.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }

                    // ── Center: Transport Controls & Scrubber ───────────────────
                    if (isCompact) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(onClick = onSkipPrevious, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Default.SkipPrevious,
                                    contentDescription = "Previous",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            PlayPauseCircle(
                                isPlaying = playerState.isPlaying,
                                isBuffering = playerState.isBuffering,
                                onPlay = onPlay,
                                onPause = onPause,
                            )
                            IconButton(onClick = onSkipNext, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Next",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            IconButton(onClick = onToggleQueue, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = "Playback Queue",
                                    tint = if (showQueue) chrome.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(onClick = onToggleLyrics, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Default.Lyrics,
                                    contentDescription = "Lyrics",
                                    tint = if (showLyrics) chrome.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.weight(0.42f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            // Controls Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                IconButton(onClick = onToggleShuffle, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Shuffle,
                                        contentDescription = "Shuffle",
                                        tint = if (playerState.isShuffleEnabled) chrome.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(onClick = onSkipPrevious, modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.SkipPrevious,
                                        contentDescription = "Previous",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                PlayPauseCircle(
                                    isPlaying = playerState.isPlaying,
                                    isBuffering = playerState.isBuffering,
                                    onPlay = onPlay,
                                    onPause = onPause,
                                )
                                IconButton(onClick = onSkipNext, modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.SkipNext,
                                        contentDescription = "Next",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                IconButton(onClick = onCycleRepeat, modifier = Modifier.size(34.dp)) {
                                    val icon = if (playerState.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = "Repeat",
                                        tint = if (playerState.repeatMode != RepeatMode.OFF) chrome.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Scrubber Progress Row
                            Row(
                                modifier = Modifier.fillMaxWidth(0.95f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = formatDuration(displayPos),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                DesktopSlimSlider(
                                    value = displayProgress,
                                    onValueChange = { newProgress ->
                                        isDraggingSlider = true
                                        dragProgress = newProgress
                                    },
                                    onValueChangeFinished = {
                                        if (durationMs > 0) {
                                            onSeekTo((dragProgress * durationMs).toLong())
                                        }
                                        isDraggingSlider = false
                                    },
                                    activeColor = chrome.accent,
                                    inactiveColor = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp),
                                )
                                Text(
                                    text = formatDuration(durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        // ── Right: Quality & Volume Controls ─────────────────────
                        Row(
                            modifier = Modifier.weight(0.31f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                        ) {
                            // Quality badge pill + Signal Path popover
                            Box(modifier = Modifier.weight(1f, fill = false)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showSignalPath = !showSignalPath }
                                        .background(chrome.accent.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp))
                                        .border(1.dp, chrome.accent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = if (isExpanded) fullBadgeText else qualityLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = chrome.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                androidx.compose.material3.DropdownMenu(
                                    expanded = showSignalPath,
                                    onDismissRequest = { showSignalPath = false },
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                        .padding(12.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "SIGNAL PATH",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = chrome.ink,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "Source: ${originLabel ?: "Online Stream"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "Format: ${track?.fileFormat?.uppercase() ?: "Unknown"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "Quality: " + if ((track?.qualityKbps ?: 0) > 0) "${track?.qualityKbps} kbps" else "Bit-perfect Lossless",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (track?.sampleRateHz != null) {
                                            Text(
                                                text = "Sample Rate: ${track.sampleRateHz} Hz",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (track?.bitsPerSample != null) {
                                            Text(
                                                text = "Bit Depth: ${track.bitsPerSample}-bit",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            text = "Engine: libmpv native audio (gapless)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))

                            IconButton(onClick = onToggleQueue, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = "Playback Queue",
                                    tint = if (showQueue) chrome.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            IconButton(onClick = onToggleLyrics, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = Icons.Default.Lyrics,
                                    contentDescription = "Lyrics",
                                    tint = if (showLyrics) chrome.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            IconButton(
                                onClick = {
                                    isMuted = !isMuted
                                    onSetVolume(if (isMuted) 0f else volume)
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = if (isMuted || volume == 0f) Icons.AutoMirrored.Filled.VolumeMute else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Volume",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            if (isExpanded) {
                                DesktopSlimSlider(
                                    value = if (isMuted) 0f else volume,
                                    onValueChange = { newVol ->
                                        isMuted = false
                                        volume = newVol
                                        onSetVolume(newVol)
                                    },
                                    activeColor = chrome.accent,
                                    inactiveColor = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.width(84.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopSlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier,
    onValueChangeFinished: () -> Unit = {},
) {
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }
    val isEngaged = isHovered || isDragging
    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isEngaged) 6.5.dp else 4.5.dp,
        label = "sliderThumbRadius",
    )
    val trackStrokeDp by animateDpAsState(
        targetValue = if (isEngaged) 4.5.dp else 3.5.dp,
        label = "sliderTrackStroke",
    )

    fun fractionFor(x: Float, width: Int, thumbRadiusPx: Float): Float {
        val startX = thumbRadiusPx
        val endX = (width.toFloat() - thumbRadiusPx).coerceAtLeast(startX)
        val span = (endX - startX).coerceAtLeast(1f)
        return ((x - startX) / span).coerceIn(0f, 1f)
    }

    Box(
        modifier = modifier
            .height(20.dp)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                val thumbRadiusPx = 6.5.dp.toPx()
                detectTapGestures { offset ->
                    latestOnValueChange(fractionFor(offset.x, size.width, thumbRadiusPx))
                    latestOnValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                val thumbRadiusPx = 6.5.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        latestOnValueChange(fractionFor(offset.x, size.width, thumbRadiusPx))
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnValueChangeFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnValueChangeFinished()
                    },
                ) { change, _ ->
                    change.consume()
                    latestOnValueChange(fractionFor(change.position.x, size.width, thumbRadiusPx))
                }
            }
            .drawBehind {
                val clamped = value.coerceIn(0f, 1f)
                val maxThumbRadius = 6.5.dp.toPx()
                val thumbRadius = thumbRadiusDp.toPx()
                val trackStroke = trackStrokeDp.toPx()
                val cy = size.height / 2f
                val startX = maxThumbRadius
                val endX = (size.width - maxThumbRadius).coerceAtLeast(startX)
                val thumbX = startX + (endX - startX) * clamped

                drawLine(
                    color = inactiveColor,
                    start = Offset(startX, cy),
                    end = Offset(endX, cy),
                    strokeWidth = trackStroke,
                    cap = StrokeCap.Round,
                )
                if (thumbX > startX) {
                    drawLine(
                        color = activeColor,
                        start = Offset(startX, cy),
                        end = Offset(thumbX, cy),
                        strokeWidth = trackStroke,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(
                    color = activeColor,
                    radius = thumbRadius,
                    center = Offset(thumbX, cy),
                )
            },
    )
}

@Composable
private fun PlayPauseCircle(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onPlay: () -> Unit,
    onPause: () -> Unit,
) {
    val chrome = LocalAlbumChrome.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val hoverScale by animateFloatAsState(
        targetValue = if (isHovered) 1.07f else 1f,
        label = "playPauseHoverScale",
    )
    Box(
        modifier = Modifier
            .size(36.dp)
            .graphicsLayer {
                scaleX = hoverScale
                scaleY = hoverScale
            }
            .clip(CircleShape)
            .background(chrome.accent, shape = CircleShape)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable {
                if (isPlaying) onPause() else onPlay()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (isBuffering) {
            CircularProgressIndicator(
                color = chrome.onAccent,
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = chrome.onAccent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun DesktopLyricsSidePanel(
    currentTrack: Track?,
    currentPositionMs: () -> Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    lyricsRepository: LyricsRepository,
    trackDao: com.stash.core.data.db.dao.TrackDao,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var retryCount by remember(currentTrack?.id, currentTrack?.title, currentTrack?.artist) {
        mutableStateOf(0)
    }
    var resolvedTrackId by remember(currentTrack?.id, currentTrack?.title, currentTrack?.artist) {
        mutableStateOf(0L)
    }
    var lyricsState by remember(currentTrack?.id, currentTrack?.title, currentTrack?.artist, retryCount) {
        mutableStateOf<LyricsViewState>(LyricsViewState.Loading)
    }

    LaunchedEffect(currentTrack?.id, currentTrack?.title, currentTrack?.artist, retryCount) {
        val track = currentTrack
        if (track == null) {
            resolvedTrackId = 0L
            lyricsState = LyricsViewState.None
            return@LaunchedEffect
        }

        lyricsState = LyricsViewState.Loading

        try {
            val persistedTrackId = withContext(Dispatchers.IO) {
                if (track.id > 0L && trackDao.getById(track.id) != null) {
                    track.id
                } else if (!track.youtubeId.isNullOrBlank()) {
                    trackDao.findByYoutubeId(track.youtubeId!!)?.id ?: 0L
                } else if (!track.spotifyUri.isNullOrBlank()) {
                    trackDao.findBySpotifyUri(track.spotifyUri!!)?.id ?: 0L
                } else {
                    0L
                }
            }
            resolvedTrackId = persistedTrackId

            val query = LyricsQuery(
                trackId = persistedTrackId,
                title = track.title,
                artist = track.artist,
                album = track.album.ifBlank { null },
                albumArtist = track.albumArtist.ifBlank { null },
                durationMs = track.durationMs.takeIf { it > 0 },
                youtubeVideoId = track.youtubeId,
                isrc = track.isrc?.takeIf { it.isNotBlank() },
                interactive = true,
                onDemand = true,
                spotifyTrackId = com.stash.data.lyrics.source.SpotifyTrackId.parse(track.spotifyUri),
            )

            val fresh = retryCount > 0
            val localLyrics = if (!fresh && persistedTrackId > 0L) {
                withContext(Dispatchers.IO) { runCatching { lyricsRepository.get(persistedTrackId) }.getOrNull() }
            } else null

            val hasUsableLocal = localLyrics != null && (
                localLyrics.instrumental ||
                    !localLyrics.ttml.isNullOrBlank() ||
                    !localLyrics.syncedLrc.isNullOrBlank() ||
                    !localLyrics.plainText.isNullOrBlank()
                )

            lyricsState = if (hasUsableLocal) {
                lyricsViewStateFromEntity(localLyrics)
            } else if (persistedTrackId > 0L) {
                val entity = withContext(Dispatchers.IO) {
                    lyricsRepository.resolveAndStore(query, fresh = fresh)
                }
                if (entity != null) {
                    lyricsViewStateFromEntity(entity)
                } else {
                    val transient = withContext(Dispatchers.IO) {
                        lyricsRepository.resolveTransient(query, fresh = fresh)
                    }
                    lyricsViewStateFromResult(transient)
                }
            } else {
                val transient = withContext(Dispatchers.IO) {
                    lyricsRepository.resolveTransient(query, fresh = fresh)
                }
                lyricsViewStateFromResult(transient)
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            lyricsState = LyricsViewState.Error(retryable = true)
        }
    }

    LaunchedEffect(resolvedTrackId) {
        if (resolvedTrackId <= 0L) return@LaunchedEffect
        lyricsRepository.observe(resolvedTrackId).collect { entity ->
            if (entity != null && lyricsState !is LyricsViewState.Loading &&
                (entity.instrumental || !entity.ttml.isNullOrBlank() || !entity.syncedLrc.isNullOrBlank() || !entity.plainText.isNullOrBlank())
            ) {
                lyricsState = lyricsViewStateFromEntity(entity)
            }
        }
    }

    val hairline = StashTheme.extendedColors.glassBorder
    val panelShape = RoundedCornerShape(12.dp)
    val panelModifier = modifier
        .fillMaxHeight()
        .clip(panelShape)
        .border(1.dp, hairline, panelShape)

    AmbientLyricsPanel(
        track = currentTrack,
        lyricsState = lyricsState,
        currentPositionMs = currentPositionMs,
        isPlaying = isPlaying,
        onSeek = onSeek,
        onRetry = { retryCount++ },
        maxContentWidth = if (isExpanded) 780.dp else Dp.Unspecified,
        showSongInfo = false,
        headerTitle = if (isExpanded) null else "Lyrics",
        fullAmbientBackground = isExpanded,
        headerActions = {
            IconButton(onClick = { retryCount++ }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh lyrics",
                )
            }
            IconButton(onClick = onToggleExpand) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                    contentDescription = if (isExpanded) "Dock lyrics" else "Expand lyrics",
                )
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close Lyrics",
                )
            }
        },
        modifier = panelModifier,
    )
}

private fun formatDuration(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
}

@Composable
private fun DesktopQueueSidePanel(
    queue: List<Track>,
    currentTrack: Track?,
    isPlaying: Boolean,
    onTrackClick: (Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalAlbumChrome.current
    val extendedColors = StashTheme.extendedColors
    val hairline = extendedColors.glassBorder
    val panelShape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier.fillMaxHeight(),
        shape = panelShape,
        border = BorderStroke(1.dp, hairline),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 20.dp),
        ) {
            // Header: Title + Track Count + Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = chrome.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Play Queue",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "(${queue.size})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Queue",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (queue.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Queue is empty",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Songs you play or add will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(queue) { index, track ->
                        val current = currentTrack
                        val isCurrent = current != null && (
                            (track.id > 0L && track.id == current.id) ||
                            (track.title == current.title && track.artist == current.artist)
                        )
                        val rowInteraction = remember { MutableInteractionSource() }
                        val isRowHovered by rowInteraction.collectIsHoveredAsState()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        isCurrent -> chrome.accent.copy(alpha = 0.14f)
                                        isRowHovered -> extendedColors.glassBackground
                                        else -> Color.Transparent
                                    },
                                )
                                .hoverable(rowInteraction)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { onTrackClick(index) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Artwork
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                val artUrl = track.albumArtPath ?: track.albumArtUrl
                                if (artUrl != null) {
                                    AsyncImage(
                                        model = artUrl,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            // Title & Artist
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) chrome.ink else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            // Remove from queue button
                            IconButton(
                                onClick = { onRemoveTrack(index) },
                                modifier = Modifier
                                    .size(28.dp)
                                    .pointerHoverIcon(PointerIcon.Hand),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove from Queue",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isRowHovered) 0.9f else 0.45f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
