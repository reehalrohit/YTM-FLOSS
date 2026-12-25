package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

enum class DesktopShortcut {
    PLAY_PAUSE, NEXT, PREV, FOCUS_SEARCH, TOGGLE_PANEL, TOGGLE_MUTE
}

fun main() = application {
    DesktopCrashStore.installHandler()

    val libraryStore = DesktopLibraryStore()
    val audioPlayer = DesktopAudioPlayer(onTrackEnded = {})
    val downloadManager = DesktopDownloadManager()
    val scrobbler = DesktopScrobbler()
    val windowState = rememberWindowState(size = DpSize(1280.dp, 820.dp))
    var shortcutSink: ((DesktopShortcut) -> Unit)? = null
    var onSaveSnapshot: (() -> Unit)? = null

    Window(
        onCloseRequest = {
            runCatching { onSaveSnapshot?.invoke() }
            runCatching { libraryStore.flush() }
            audioPlayer.release()
            exitApplication()
        },
        title = "YTM Floss Desktop ${DesktopUpdateChecker.CURRENT_VERSION}",
        state = windowState,
        onPreviewKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) return@Window false
            val mod = event.isCtrlPressed || event.isMetaPressed
            val shortcut = when {
                mod && event.key == Key.F -> DesktopShortcut.FOCUS_SEARCH
                mod && event.key == Key.L -> DesktopShortcut.TOGGLE_PANEL
                mod && event.key == Key.M -> DesktopShortcut.TOGGLE_MUTE
                mod && event.key == Key.DirectionRight -> DesktopShortcut.NEXT
                mod && event.key == Key.DirectionLeft -> DesktopShortcut.PREV
                mod && event.key == Key.Spacebar -> DesktopShortcut.PLAY_PAUSE
                else -> null
            }
            if (shortcut != null) {
                shortcutSink?.invoke(shortcut)
                true
            } else {
                false
            }
        }
    ) {
        YtmFlossDesktopApp(
            audioPlayer = audioPlayer,
            libraryStore = libraryStore,
            downloadManager = downloadManager,
            scrobbler = scrobbler,
            isWindowMinimized = windowState.isMinimized,
            registerShortcuts = { sink -> shortcutSink = sink },
            registerSaveOnClose = { saver -> onSaveSnapshot = saver }
        )
    }
}
