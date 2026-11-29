package com.stash.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.stash.core.auth.model.AuthService
import com.stash.core.auth.model.AuthState
import com.stash.core.model.AlbumColourMode
import com.stash.core.model.DownloadMode
import com.stash.core.model.QualityTier
import com.stash.core.model.ThemeMode
import com.stash.core.ui.ambient.LocalAlbumChrome
import com.stash.core.ui.theme.StashTheme
import com.stash.data.download.lossless.RoutingState
import com.stash.data.download.lossless.qbdlx.QobuzLoginResult
import com.stash.desktop.di.DesktopComponent
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopSettingsScreen(
    component: DesktopComponent,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val chrome = LocalAlbumChrome.current
    val extendedColors = StashTheme.extendedColors

    val appPaths = remember(component) { component.appPaths() }
    val platformInfo = remember(component) { component.platformInfo() }
    val tokenManager = remember(component) { component.tokenManager() }
    val streamingPreference = remember(component) { component.streamingPreference() }
    val themePreference = remember(component) { component.themePreference() }
    val qualityPreference = remember(component) { component.qualityPreference() }
    val qobuzAccountConnector = remember(component) { component.qobuzAccountConnector() }
    val losslessSourcePreferences = remember(component) { component.losslessSourcePreferences() }
    val losslessAvailability = remember(component) { component.losslessAvailability() }
    val losslessConfigFetcher = remember(component) { component.losslessConfigFetcher() }
    val syncViewModel = remember(component) { component.syncViewModel() }

    val mpvStatusMessage = if (component.mpvPlaybackEngine().isNativeEngineAvailable) {
        "libmpv initialized and active"
    } else {
        "libmpv not detected (fallback mode)"
    }

    var cacheClearedMessage by remember { mutableStateOf<String?>(null) }

    // Dialog states
    var showSpotifyDialog by remember { mutableStateOf(false) }
    var showYouTubeDialog by remember { mutableStateOf(false) }
    var showQobuzDialog by remember { mutableStateOf(false) }

    // Reactive states
    val isStreamingEnabled by streamingPreference.enabled.collectAsState(initial = true)
    val themeMode by themePreference.themeMode.collectAsState(initial = ThemeMode.DARK)
    val amoledDark by themePreference.amoledDark.collectAsState(initial = true)
    val albumColours by themePreference.albumColours.collectAsState(initial = AlbumColourMode.FOLLOW_SONG)
    val isLosslessStreamingEnabled by losslessSourcePreferences.enabled.collectAsState(initial = true)
    val currentQualityTier by qualityPreference.qualityTier.collectAsState(initial = QualityTier.MAX)
    val currentDownloadMode by losslessSourcePreferences.downloadMode.collectAsState(initial = DownloadMode.LOSSLESS)
    val youtubeFallback by losslessSourcePreferences.youtubeFallbackEnabled.collectAsState(initial = false)
    val routingRows by losslessAvailability.routingRows.collectAsState(initial = emptyList())
    val configTidalRelay by losslessConfigFetcher.tidalRelay.collectAsState()

    val spotifyAccounts = remember(component) { component.spotifyAccounts() }
    val spotifyAuthState by spotifyAccounts.spotifyAuthState.collectAsState()
    val youTubeAuthState by tokenManager.youTubeAuthState.collectAsState()

    val isSpotifyConnected = spotifyAuthState is AuthState.Connected
    val isYouTubeConnected = youTubeAuthState is AuthState.Connected

    var qobuzConnectedEmail by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showQobuzDialog) {
        qobuzConnectedEmail = qobuzAccountConnector.connectedEmail()
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isCompact = maxWidth < 660.dp
        val horizontalPadding = if (isCompact) 16.dp else 36.dp

        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = horizontalPadding, vertical = 24.dp),
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Playback mode, audio quality, streaming credentials, and appearance",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(24.dp))

            // ── 1. Playback & Library Mode (Streaming vs Download) ────────────
            SettingsSectionHeader(title = "Playback & Library Mode", icon = Icons.Default.MusicNote)
            SettingsGroupContainer {
                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ModeCard(
                            title = "Streaming Mode (Online)",
                            subtitle = "Stream entire library on-demand. Requires active internet connection.",
                            icon = Icons.Default.Cloud,
                            isSelected = isStreamingEnabled,
                            onClick = { syncViewModel.setStreamingEnabled(true) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ModeCard(
                            title = "Download Mode (Offline)",
                            subtitle = "Play saved music locally from disk. Hides un-downloaded tracks from library.",
                            icon = Icons.Default.Download,
                            isSelected = !isStreamingEnabled,
                            onClick = { syncViewModel.setStreamingEnabled(false) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ModeCard(
                            title = "Streaming Mode (Online)",
                            subtitle = "Stream entire library on-demand. Requires active internet connection.",
                            icon = Icons.Default.Cloud,
                            isSelected = isStreamingEnabled,
                            onClick = { syncViewModel.setStreamingEnabled(true) },
                            modifier = Modifier.weight(1f),
                        )
                        ModeCard(
                            title = "Download Mode (Offline)",
                            subtitle = "Play saved music locally from disk. Hides un-downloaded tracks from library.",
                            icon = Icons.Default.Download,
                            isSelected = !isStreamingEnabled,
                            onClick = { syncViewModel.setStreamingEnabled(false) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))

            // ── 2. Audio & Download Quality ────────────────────────────────────
            SettingsSectionHeader(title = "Audio & Download Quality", icon = Icons.Default.Audiotrack)
            SettingsGroupContainer {
                Text(
                    text = "Audio Quality Tier",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Governs maximum bitrates for downloads and stream resolution",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    QualityTier.entries.forEach { tier ->
                        FilterChip(
                            selected = currentQualityTier == tier,
                            onClick = { scope.launch { qualityPreference.setQualityTier(tier) } },
                            label = { Text("${tier.label} (${tier.bitrateKbps}k)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }

                SettingsDivider()

                Text(
                    text = "Download Mode Target",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "What downloads save to local storage: lossless FLAC or high-bitrate lossy",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DownloadMode.entries.forEach { mode ->
                        val label = when (mode) {
                            DownloadMode.LOSSLESS -> "Lossless (FLAC)"
                            DownloadMode.AAC -> "Tidal AAC (320k)"
                            DownloadMode.OPUS -> "YouTube (Opus)"
                        }
                        FilterChip(
                            selected = currentDownloadMode == mode,
                            onClick = { scope.launch { losslessSourcePreferences.setDownloadMode(mode) } },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }

                SettingsDivider()

                SettingsToggleRow(
                    title = "Lossless FLAC Streaming",
                    subtitle = "Prioritize studio-quality 16-bit/24-bit FLAC from Qobuz & Tidal when streaming online",
                    checked = isLosslessStreamingEnabled,
                    onCheckedChange = { scope.launch { losslessSourcePreferences.setEnabled(it) } },
                )

                SettingsDivider()

                SettingsToggleRow(
                    title = "Lossy Fallback when FLAC Unavailable",
                    subtitle = "Falls back to 320kbps lossy audio if the song cannot be found on Qobuz/Tidal",
                    checked = youtubeFallback,
                    onCheckedChange = { scope.launch { losslessSourcePreferences.setYoutubeFallbackEnabled(it) } },
                )

                if (routingRows.isNotEmpty()) {
                    SettingsDivider()
                    Text(
                        text = "Active Lossless Routing Status",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        routingRows.forEach { row ->
                            val isActive = row.state != RoutingState.NOT_CONFIGURED
                            RoutingStatusRow(
                                label = row.label,
                                detail = row.detail,
                                isActive = isActive,
                            )
                        }
                        val tidalActive = configTidalRelay != null
                        RoutingStatusRow(
                            label = "Tidal Lossless",
                            detail = if (tidalActive) "configured (Stash relay)" else "not configured",
                            isActive = tidalActive,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))

            // ── 3. Connected Services & Credentials ────────────────────────────
            SettingsSectionHeader(title = "Connected Services & Credentials", icon = Icons.Default.Cloud)
            SettingsGroupContainer {
                SettingsServiceRow(
                    serviceName = "Spotify",
                    detail = if (isSpotifyConnected) "sp_dc cookie connected (encrypted at rest with AES-256)" else "Connect sp_dc cookie to sync liked songs and playlists",
                    status = if (isSpotifyConnected) "Connected" else "Connect",
                    accentColor = extendedColors.spotifyGreen,
                    isConnected = isSpotifyConnected,
                    onAction = {
                        if (isSpotifyConnected) {
                            scope.launch { tokenManager.clearAuth(AuthService.SPOTIFY) }
                        } else {
                            showSpotifyDialog = true
                        }
                    },
                )
                SettingsDivider()

                SettingsServiceRow(
                    serviceName = "YouTube Music",
                    detail = if (isYouTubeConnected) "YouTube session cookie connected (encrypted at rest)" else "Connect cookies for age-restricted & premium streaming/downloads",
                    status = if (isYouTubeConnected) "Connected" else "Connect",
                    accentColor = extendedColors.youtubeRed,
                    isConnected = isYouTubeConnected,
                    onAction = {
                        if (isYouTubeConnected) {
                            scope.launch { tokenManager.clearAuth(AuthService.YOUTUBE_MUSIC) }
                        } else {
                            showYouTubeDialog = true
                        }
                    },
                )
                SettingsDivider()

                val isQobuzConnected = !qobuzConnectedEmail.isNullOrBlank()
                SettingsServiceRow(
                    serviceName = "Qobuz (Lossless FLAC)",
                    detail = if (isQobuzConnected) "Logged in as $qobuzConnectedEmail (encrypted credentials)" else "Bring your own Qobuz subscription for studio-quality 24-bit FLAC",
                    status = if (isQobuzConnected) "Connected" else "Connect",
                    accentColor = extendedColors.cyan,
                    isConnected = isQobuzConnected,
                    onAction = {
                        if (isQobuzConnected) {
                            scope.launch {
                                qobuzAccountConnector.disconnect()
                                qobuzConnectedEmail = null
                            }
                        } else {
                            showQobuzDialog = true
                        }
                    },
                )
            }
            Spacer(modifier = Modifier.height(24.dp))

            // ── 4. Appearance & Theme (persisted, matching Android) ────────────
            SettingsSectionHeader(title = "Appearance", icon = Icons.Default.Palette)
            SettingsGroupContainer {
                Text(
                    text = "Theme",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(10.dp))
                val themeChoices = listOf(
                    Triple(ThemeMode.SYSTEM, "System", Icons.Default.BrightnessAuto to "Follow OS appearance"),
                    Triple(ThemeMode.DARK, "Dark", Icons.Default.DarkMode to "Low-glare dark canvas"),
                    Triple(ThemeMode.LIGHT, "Light", Icons.Default.LightMode to "Warm lavender & white"),
                )
                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        themeChoices.forEach { (mode, title, iconAndSub) ->
                            ThemeCard(
                                title = title,
                                subtitle = iconAndSub.second,
                                icon = iconAndSub.first,
                                isSelected = themeMode == mode,
                                onClick = { scope.launch { themePreference.setThemeMode(mode) } },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        themeChoices.forEach { (mode, title, iconAndSub) ->
                            ThemeCard(
                                title = title,
                                subtitle = iconAndSub.second,
                                icon = iconAndSub.first,
                                isSelected = themeMode == mode,
                                onClick = { scope.launch { themePreference.setThemeMode(mode) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                SettingsDivider()

                SettingsToggleRow(
                    title = "Pure Black (AMOLED)",
                    subtitle = "Use true #000000 canvas in Dark mode (dormant while Light theme is active)",
                    checked = amoledDark,
                    onCheckedChange = { scope.launch { themePreference.setAmoledDark(it) } },
                )

                SettingsDivider()

                Text(
                    text = "Album Colours",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Tint accents and Home's top glow from the currently playing song's artwork",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = albumColours == AlbumColourMode.FOLLOW_SONG,
                        onClick = { scope.launch { themePreference.setAlbumColours(AlbumColourMode.FOLLOW_SONG) } },
                        label = { Text("Follow song") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                    FilterChip(
                        selected = albumColours == AlbumColourMode.NEUTRAL,
                        onClick = { scope.launch { themePreference.setAlbumColours(AlbumColourMode.NEUTRAL) } },
                        label = { Text("Neutral") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))

            // ── 5. Storage & Cache ─────────────────────────────────────────────
            SettingsSectionHeader(title = "Storage & Cache", icon = Icons.Default.Folder)
            SettingsGroupContainer {
                SettingsDetailRow(
                    label = "Application Data Directory",
                    value = appPaths.filesDir.absolutePath,
                )
                SettingsDivider()
                SettingsDetailRow(
                    label = "Cache Directory",
                    value = appPaths.cacheDir.absolutePath,
                )
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            try {
                                appPaths.cacheDir.deleteRecursively()
                                appPaths.cacheDir.mkdirs()
                                cacheClearedMessage = "Cache cleared successfully."
                            } catch (e: Exception) {
                                cacheClearedMessage = "Failed to clear cache: ${e.message}"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Temporary Cache")
                    }
                    if (cacheClearedMessage != null) {
                        Text(
                            text = cacheClearedMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = chrome.ink,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))

            // ── 6. System Information ──────────────────────────────────────────
            SettingsSectionHeader(title = "System & Environment", icon = Icons.Default.Computer)
            SettingsGroupContainer {
                SettingsDetailRow(
                    label = "Operating System",
                    value = "${platformInfo.osName} (${System.getProperty("os.arch")})",
                )
                SettingsDivider()
                SettingsDetailRow(
                    label = "Playback Engine",
                    value = mpvStatusMessage,
                )
                SettingsDivider()
                SettingsDetailRow(
                    label = "Java Runtime Environment",
                    value = "JVM ${System.getProperty("java.version")} (${System.getProperty("java.vendor")})",
                )
                SettingsDivider()
                SettingsDetailRow(
                    label = "Stash Desktop Version",
                    value = "1.0.0 (Compose Multiplatform Desktop)",
                )
            }
            Spacer(modifier = Modifier.height(36.dp))
        }
    }

    // ── Dialogs ────────────────────────────────────────────────────────────

    if (showSpotifyDialog) {
        var spDcInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSpotifyDialog = false },
            title = { Text("Connect Spotify Account") },
            text = {
                Column {
                    Text(
                        text = "Paste your 'sp_dc' cookie from open.spotify.com. It is encrypted at rest using OS-level AES-256 (DPAPI on Windows / Keychain on macOS).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = spDcInput,
                        onValueChange = { spDcInput = it },
                        label = { Text("sp_dc Cookie") },
                        placeholder = { Text("AQB...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cookie = spDcInput.trim()
                        if (cookie.isNotBlank()) {
                            scope.launch {
                                spotifyAccounts.connectSpotifyWithCookie(cookie)
                                showSpotifyDialog = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Save & Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSpotifyDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showYouTubeDialog) {
        var ytCookieInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showYouTubeDialog = false },
            title = { Text("Connect YouTube Music Cookies") },
            text = {
                Column {
                    Text(
                        text = "Paste cookies.txt content or raw Cookie header from music.youtube.com for age-restricted / premium stream access. Encrypted at rest.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = ytCookieInput,
                        onValueChange = { ytCookieInput = it },
                        label = { Text("Cookie Content") },
                        placeholder = { Text("SAPISID=...; HSID=... or # Netscape HTTP Cookie File") },
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cookie = ytCookieInput.trim()
                        if (cookie.isNotBlank()) {
                            scope.launch {
                                tokenManager.connectYouTubeWithCookie(cookie)
                                showYouTubeDialog = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Save Cookies")
                }
            },
            dismissButton = {
                TextButton(onClick = { showYouTubeDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showQobuzDialog) {
        var emailInput by remember { mutableStateOf("") }
        var passwordInput by remember { mutableStateOf("") }
        var isLoggingIn by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isLoggingIn) showQobuzDialog = false },
            title = { Text("Qobuz Account Login") },
            text = {
                Column {
                    Text(
                        text = "Sign in to your Qobuz account to enable direct Hi-Res 24-bit/192kHz FLAC streaming and downloads. Tokens are encrypted at rest with AES-256.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text("Qobuz Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Qobuz Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            errorMessage = null
                            isLoggingIn = true
                            val res = qobuzAccountConnector.connect(emailInput.trim(), passwordInput)
                            isLoggingIn = false
                            when (res) {
                                is QobuzLoginResult.Success -> {
                                    qobuzConnectedEmail = emailInput.trim()
                                    showQobuzDialog = false
                                }
                                is QobuzLoginResult.InvalidCredentials -> {
                                    errorMessage = "Invalid email or password"
                                }
                                is QobuzLoginResult.FreeAccount -> {
                                    errorMessage = "This Qobuz account does not have a lossless subscription"
                                }
                                is QobuzLoginResult.Error -> {
                                    errorMessage = "Network or server error connecting to Qobuz"
                                }
                            }
                        }
                    },
                    enabled = !isLoggingIn && emailInput.isNotBlank() && passwordInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    if (isLoggingIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text("Sign In")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showQobuzDialog = false }, enabled = !isLoggingIn) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}

@Composable
private fun RoutingStatusRow(
    label: String,
    detail: String,
    isActive: Boolean,
) {
    val success = StashTheme.extendedColors.success
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        if (isActive) success else MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(4.dp),
                    ),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isActive) success else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String, icon: ImageVector) {
    val chrome = LocalAlbumChrome.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = chrome.ink,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun SettingsGroupContainer(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, StashTheme.extendedColors.glassBorder),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsDetailRow(
    label: String,
    value: String,
    description: String? = null,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (description != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SettingsServiceRow(
    serviceName: String,
    detail: String,
    status: String,
    accentColor: Color,
    isConnected: Boolean = false,
    onAction: () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accentColor, shape = RoundedCornerShape(4.dp)),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = serviceName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        OutlinedButton(
            onClick = onAction,
            shape = RoundedCornerShape(8.dp),
            colors = if (isConnected) {
                ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary,
                )
            } else {
                ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            },
        ) {
            Text(if (isConnected) "Disconnect" else status, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .height(1.dp)
            .background(StashTheme.extendedColors.glassBorder),
    )
}

@Composable
private fun ModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerBg = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentCol = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryCol = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        StashTheme.extendedColors.glassBorder
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = containerBg,
        contentColor = contentCol,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) contentCol else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Active Mode",
                        tint = contentCol,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = contentCol,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = secondaryCol,
            )
        }
    }
}

@Composable
private fun ThemeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerBg = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentCol = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryCol = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        StashTheme.extendedColors.glassBorder
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = containerBg,
        contentColor = contentCol,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) contentCol else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Selected",
                        tint = contentCol,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = contentCol,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = secondaryCol,
            )
        }
    }
}
