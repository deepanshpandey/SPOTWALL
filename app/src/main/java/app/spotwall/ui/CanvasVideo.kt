package app.spotwall.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.io.IOException
import kotlin.math.max

/** Wraps a muted, looping [MediaPlayer] drawing into a [TextureView] (center-cropped). No extra dependency. */
private class CanvasPlayer(
    private val url: String,
    private val onFirstFrame: () -> Unit,
    private val onFailed: () -> Unit,
) {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var view: TextureView? = null
    private var prepared = false
    private var videoW = 0
    private var videoH = 0

    var wantPlay = true
    var hostVisible = true

    /** Which part of the video's overscan stays visible: -1 = top edge, 0 = centre, +1 = bottom edge. */
    var yBias = 0f
        set(value) {
            field = value
            applyCrop()
        }

    fun bind(textureView: TextureView) {
        view = textureView
        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                start(st)
                applyCrop()
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = applyCrop()

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                release()
                return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
        }
    }

    private fun start(st: SurfaceTexture) {
        if (player != null) return
        val s = Surface(st)
        surface = s
        val p = MediaPlayer()
        player = p
        try {
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build(),
            )
            p.setDataSource(url)
            p.setSurface(s)
            p.isLooping = true
            p.setVolume(0f, 0f)
            p.setOnVideoSizeChangedListener { _, w, h ->
                videoW = w
                videoH = h
                applyCrop()
            }
            p.setOnPreparedListener {
                prepared = true
                applyPlayState()
            }
            p.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) onFirstFrame()
                false
            }
            p.setOnErrorListener { _, _, _ ->
                onFailed()
                true
            }
            p.prepareAsync()
        } catch (_: IOException) {
            onFailed()
        } catch (_: IllegalStateException) {
            onFailed()
        } catch (_: IllegalArgumentException) {
            onFailed()
        } catch (_: SecurityException) {
            onFailed()
        }
    }

    /** Playback position and loop length, for syncing the precomputed background. 0 when not ready. */
    fun positionMs(): Long = try { if (prepared) player?.currentPosition?.toLong() ?: 0L else 0L } catch (_: IllegalStateException) { 0L }
    fun durationMs(): Long = try { if (prepared) player?.duration?.toLong() ?: 0L else 0L } catch (_: IllegalStateException) { 0L }

    fun applyPlayState() {
        val p = player ?: return
        if (!prepared) return
        try {
            val shouldPlay = wantPlay && hostVisible
            if (shouldPlay && !p.isPlaying) p.start() else if (!shouldPlay && p.isPlaying) p.pause()
        } catch (_: IllegalStateException) {
            onFailed()
        }
    }

    private fun applyCrop() {
        val v = view ?: return
        if (v.width == 0 || v.height == 0 || videoW == 0 || videoH == 0) return
        val vw = v.width.toFloat()
        val vh = v.height.toFloat()
        val scale = max(vw / videoW, vh / videoH)
        val m = Matrix()
        m.setScale(videoW * scale / vw, videoH * scale / vh, vw / 2f, vh / 2f)
        // The video is taller than the view when it is cropped; slide the picture inside that spare height so the
        // view stays full (no empty strip) and the chosen part of the frame shows.
        val spare = (videoH * scale - vh).coerceAtLeast(0f) / 2f
        m.postTranslate(0f, -yBias.coerceIn(-1f, 1f) * spare)
        v.setTransform(m)
    }

    fun release() {
        prepared = false
        player?.let {
            it.setOnErrorListener(null)
            it.setOnInfoListener(null)
            it.setOnPreparedListener(null)
            try { it.release() } catch (_: IllegalStateException) { }
        }
        player = null
        surface?.release()
        surface = null
    }
}

/**
 * Full-bleed looping video. Fades in only after the first frame is on screen, pauses while the song is
 * paused or the app is in the background, and reports failures so the caller can fall back to cover art.
 */
@Composable
fun CanvasVideo(
    url: String,
    playing: Boolean,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
    yBias: Float = 0f,
    /** Called every ~120 ms with a 24 px copy of the current frame, for the blurred background (as Velours does). */
    onAmbient: ((Bitmap) -> Unit)? = null,
    /** True once the first frame is on screen, so whatever sits under the video need not be drawn. */
    onShown: ((Boolean) -> Unit)? = null,
    /** 0 = hand frames over as they are (the GPU blurs them); above 0 = blur and bake each frame here, once. */
    cpuBlurRadius: Int = 0,
) {
    key(url) {
        var ready by remember { mutableStateOf(false) }
        // Shown the moment the first frame is ready (no fade), as in Velours.
        val alpha = if (ready) 1f else 0f
        val shownSink by rememberUpdatedState(onShown)
        LaunchedEffect(ready) { shownSink?.invoke(ready) }
        val canvasPlayer = remember { CanvasPlayer(url, onFirstFrame = { ready = true }, onFailed = onFailed) }
        var view by remember { mutableStateOf<TextureView?>(null) }
        val ambientSink by rememberUpdatedState(onAmbient)
        // The blurred background follows the video exactly. The first time round the loop, a tiny copy of the frame
        // the video is showing is taken and stored by loop position; from then on the stored copies are replayed by
        // the player's own position, with nothing left to read, decode or wait for.
        LaunchedEffect(ready, cpuBlurRadius) {
            if (!ready) return@LaunchedEffect
            fun finish(b: Bitmap) = if (cpuBlurRadius > 0) softenedAmbient(b, cpuBlurRadius) else b
            var table: Array<Bitmap?>? = null
            var last = -1
            while (true) {
                withFrameNanos { }
                val sink = ambientSink ?: continue
                val dur = canvasPlayer.durationMs()
                val n = ambientFrameCount(dur)
                if (n == 0) {
                    // Unknown or very long loop: no table, just follow the picture.
                    view?.getBitmap(24, 43)?.let { sink(finish(it)) }
                    continue
                }
                val t = table?.takeIf { it.size == n } ?: arrayOfNulls<Bitmap>(n).also { table = it; last = -1 }
                val i = loopFrameIndex(canvasPlayer.positionMs(), dur, n)
                val stored = t[i]
                if (stored != null) {
                    if (i != last) { last = i; sink(stored) }
                } else {
                    val bmp = view?.getBitmap(24, 43)?.let(::finish) ?: continue
                    t[i] = bmp
                    last = i
                    sink(bmp)
                }
            }
        }
        DisposableEffect(Unit) {
            onDispose {
                canvasPlayer.release()
            }
        }
        LaunchedEffect(yBias) { canvasPlayer.yBias = yBias }
        LaunchedEffect(playing) {
            canvasPlayer.wantPlay = playing
            canvasPlayer.applyPlayState()
        }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            canvasPlayer.hostVisible = false
            canvasPlayer.applyPlayState()
        }
        LifecycleEventEffect(Lifecycle.Event.ON_START) {
            canvasPlayer.hostVisible = true
            canvasPlayer.applyPlayState()
        }

        Box(modifier) {
            AndroidView(
                factory = { ctx -> TextureView(ctx).also { tv -> canvasPlayer.bind(tv); view = tv } },
                modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha },
            )
        }
    }
}
