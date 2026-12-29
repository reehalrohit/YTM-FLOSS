package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.layout.StackPane
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.scene.paint.Color as FxColor

/**
 * Coordinates the currently active JavaFX [MediaPlayer] with any mounted [MediaView]
 * embedded inside Compose Desktop via [SwingPanel].
 */
object DesktopVideoHost {
    @Volatile
    private var activeView: MediaView? = null

    @Volatile
    private var activePlayer: MediaPlayer? = null

    fun setPlayer(player: MediaPlayer?) {
        activePlayer = player
        runCatching {
            Platform.runLater {
                runCatching { activeView?.mediaPlayer = player }
            }
        }
    }

    fun attachView(view: MediaView) {
        activeView = view
        val player = activePlayer
        runCatching {
            Platform.runLater {
                runCatching { view.mediaPlayer = player }
            }
        }
    }

    fun detachView(view: MediaView) {
        if (activeView === view) {
            activeView = null
        }
        runCatching {
            Platform.runLater {
                runCatching { view.mediaPlayer = null }
            }
        }
    }
}

@Composable
fun DesktopVideoView(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val holder = remember { arrayOfNulls<MediaView>(1) }
    val jfxPanel = remember {
        JFXPanel().apply {
            Platform.runLater {
                val mv = MediaView().apply {
                    isPreserveRatio = true
                }
                val root = StackPane(mv).apply {
                    style = "-fx-background-color: #000000;"
                }
                mv.fitWidthProperty().bind(root.widthProperty())
                mv.fitHeightProperty().bind(root.heightProperty())
                scene = Scene(root, FxColor.BLACK)
                holder[0] = mv
                DesktopVideoHost.attachView(mv)
            }
        }
    }

    DisposableEffect(jfxPanel) {
        onDispose {
            holder[0]?.let { DesktopVideoHost.detachView(it) }
            holder[0] = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black)
            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
    ) {
        SwingPanel(
            background = Color.Black,
            factory = { jfxPanel },
            modifier = Modifier.fillMaxSize()
        )
    }
}
