package io.github.reehalrohit.ytmfloss.player

import android.view.TextureView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

/**
 * Leak-safe in-process bridge between [MusicPlaybackService]'s ExoPlayer and the Compose
 * [TextureView] used when Video playback mode is active.
 */
object VideoSurfaceHost {
    interface Listener {
        fun onVideoSurfaceAttached(view: TextureView)
        fun onVideoSurfaceDetached(view: TextureView)
    }

    @Volatile
    private var viewRef: WeakReference<TextureView>? = null

    @Volatile
    private var listener: Listener? = null

    private val _aspectRatio = MutableStateFlow(16f / 9f)
    val aspectRatio: StateFlow<Float> = _aspectRatio.asStateFlow()

    fun setListener(newListener: Listener?) {
        listener = newListener
        val current = viewRef?.get()
        if (newListener != null && current != null) {
            newListener.onVideoSurfaceAttached(current)
        }
    }

    fun attach(view: TextureView) {
        viewRef = WeakReference(view)
        listener?.onVideoSurfaceAttached(view)
    }

    fun detach(view: TextureView) {
        if (viewRef?.get() === view) {
            viewRef = null
        }
        listener?.onVideoSurfaceDetached(view)
    }

    fun currentView(): TextureView? = viewRef?.get()

    fun updateAspectRatio(width: Int, height: Int, pixelWidthHeightRatio: Float = 1f) {
        if (width <= 0 || height <= 0) return
        val raw = (width.toFloat() * pixelWidthHeightRatio) / height.toFloat()
        if (raw.isFinite() && raw > 0f) {
            _aspectRatio.value = raw.coerceIn(0.6f, 2.3f)
        }
    }
}
