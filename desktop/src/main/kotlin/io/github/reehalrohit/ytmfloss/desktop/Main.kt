package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    val libraryStore = DesktopLibraryStore()
    val audioPlayer = DesktopAudioPlayer(onTrackEnded = {})

    Window(
        onCloseRequest = {
            audioPlayer.release()
            exitApplication()
        },
        title = "YTM Floss Desktop",
        state = rememberWindowState(size = DpSize(1200.dp, 780.dp))
    ) {
        YtmFlossDesktopApp(
            audioPlayer = audioPlayer,
            libraryStore = libraryStore
        )
    }
}
