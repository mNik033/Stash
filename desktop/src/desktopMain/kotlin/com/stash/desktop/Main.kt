package com.stash.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import com.stash.core.model.ThemeMode
import com.stash.core.ui.theme.StashTheme
import com.stash.desktop.di.DaggerDesktopComponent
import com.stash.desktop.ui.DesktopScaffold
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.WString
import java.awt.Dimension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

private interface WindowsShell32 : Library {
    fun SetCurrentProcessExplicitAppUserModelID(appID: WString): Int

    companion object {
        val INSTANCE: WindowsShell32? = try {
            if (Platform.isWindows()) {
                Native.load("shell32", WindowsShell32::class.java)
            } else null
        } catch (_: Throwable) { null }
    }
}

fun main() {
    if (Platform.isWindows()) {
        try {
            WindowsShell32.INSTANCE?.SetCurrentProcessExplicitAppUserModelID(WString("Stash.MusicPlayer"))
        } catch (_: Throwable) {
            // Ignore if not supported
        }
    }

    application {
        val appScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.IO) }
        val component = remember {
            val comp = DaggerDesktopComponent.create()
            appScope.launch {
                comp.startupRecovery().run()
            }
            runCatching {
                val fetcher = comp.losslessConfigFetcher()
                if (fetcher.enabled) {
                    fetcher.start(appScope)
                } else {
                    appScope.launch { fetcher.loadCached() }
                }
            }
            comp
        }
        val themePreference = remember { component.themePreference() }
        val themeMode by themePreference.themeMode.collectAsState(initial = ThemeMode.DARK)
        val amoledDark by themePreference.amoledDark.collectAsState(initial = true)
        val systemDark = isSystemInDarkTheme()
        val isDarkTheme = when (themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> systemDark
        }

        Window(
            onCloseRequest = {
                runCatching {
                    runBlocking {
                        withTimeoutOrNull(1_500L) {
                            component.desktopPlayerRepository().persistPlaybackStateNow()
                        }
                    }
                }
                runCatching { component.macOsMediaControls().close() }
                runCatching { component.mpvPlaybackEngine().close() }
                exitApplication()
            },
            title = "Stash",
            state = remember { WindowState(width = 1200.dp, height = 800.dp) },
        ) {
            LaunchedEffect(window) {
                window.minimumSize = Dimension(680, 520)
            }

            val hwnd = remember {
                if (Platform.isWindows()) {
                    try {
                        Native.getWindowID(this.window)
                    } catch (_: Throwable) { 0L }
                } else {
                    0L
                }
            }
            LaunchedEffect(hwnd) {
                if (hwnd != 0L && Platform.isWindows()) {
                    component.mpvPlaybackEngine().attachWindowHandle(hwnd)
                }
                if (Platform.isMac()) {
                    component.macOsMediaControls().start()
                }
            }

            StashTheme(
                darkTheme = isDarkTheme,
                amoled = amoledDark,
            ) {
                DesktopScaffold(
                    component = component,
                )
            }
        }
    }
}
