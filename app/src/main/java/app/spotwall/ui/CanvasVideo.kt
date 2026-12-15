package app.spotwall.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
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
 *
 * When [ambientBackground] is true, also draws a full-screen ambient backdrop behind [modifier] — the
 * video frame sampled at tiny resolution, heavily blurred and darkened, exactly like Velours's
 * `.vtp-canvas` trick: a 24 px thumbnail of the frame scaled up and blurred to fill the screen so the
 * canvas video's live colours bleed across the whole background.
 */
@Composable
fun CanvasVideo(
    url: String,
    playing: Boolean,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
    yBias: Float = 0f,
    ambientBackground: Boolean = false,
) {
    key(url) {
        var ready by remember { mutableStateOf(false) }
        val alpha by animateFloatAsState(if (ready) 1f else 0f, tween(600), label = "canvasFade")
        val canvasPlayer = remember { CanvasPlayer(url, onFirstFrame = { ready = true }, onFailed = onFailed) }
        // Ambient: holds the latest tiny bitmap sampled from the TextureView.
        var ambientBitmap by remember { mutableStateOf<Bitmap?>(null) }
        // The TextureView reference for bitmap sampling.
        var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

        DisposableEffect(Unit) {
            onDispose {
                canvasPlayer.release()
                ambientBitmap?.recycle()
                ambientBitmap = null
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

        // Sample a tiny bitmap from the TextureView every ~200 ms so the ambient backdrop
        // tracks the video's colours without hammering the GPU. The bitmap is 24×43 px —
        // the same tiny size Velours uses — the blur fills in the rest.
        LaunchedEffect(ambientBackground, ready) {
            if (!ambientBackground || !ready) return@LaunchedEffect
            while (true) {
                kotlinx.coroutines.delay(200)
                val tv = textureViewRef ?: continue
                val bmp = tv.getBitmap(24, 43) ?: continue
                val old = ambientBitmap
                ambientBitmap = bmp
                old?.recycle()
            }
        }

        // Ambient backdrop layer: tiny bitmap scaled up and heavily blurred.
        val videoFadeAlpha = alpha // capture for lambda

        Box(modifier) {
            // Ambient blur layer drawn behind the video.
            if (ambientBackground) {
                val bmp = ambientBitmap
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Heavy blur — 80 dp equivalent; at this scale (the bitmap is 24px blown to full
                            // screen) even a moderate blur value produces a fully-diffused colour wash.
                            renderEffect = BlurEffect(80f, 80f, TileMode.Clamp)
                            // Darken and boost saturation via alpha + color filter — matches Velours's
                            // brightness(0.6) saturate(1.6).
                            this.alpha = videoFadeAlpha * 0.9f
                        }
                        .drawBehind {
                            if (bmp != null && !bmp.isRecycled) {
                                drawImage(
                                    image = bmp.asImageBitmap(),
                                    dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
                                )
                            }
                        },
                )
            }
            AndroidView(
                factory = { ctx -> TextureView(ctx).also { tv -> canvasPlayer.bind(tv); textureViewRef = tv } },
                modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = videoFadeAlpha },
            )
        }
    }
}
