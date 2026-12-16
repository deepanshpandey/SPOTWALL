package app.spotwall.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.spotwall.AmbientMode
import app.spotwall.AppViewModel
import app.spotwall.CanvasStatus
import app.spotwall.LyricsUi
import app.spotwall.spotify.ConnectionIssue
import app.spotwall.spotify.Modes
import app.spotwall.spotify.QueueItem
import app.spotwall.spotify.TrackInfo

private const val IDLE_MS = 5_000L
private val PLAYER_MAX_WIDTH = 420.dp
private const val WAKE_GUARD_MS = 600L

private enum class Panel { Lyrics, Queue, None }

@Composable
fun NowPlayingScreen(vm: AppViewModel, onLogout: () -> Unit, onShowIntro: () -> Unit) {
    val track by vm.track.collectAsStateWithLifecycle()
    val modes by vm.modes.collectAsStateWithLifecycle()
    val cover by vm.cover.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()
    val issue by vm.issue.collectAsStateWithLifecycle()
    val canvasUrl by vm.canvasUrl.collectAsStateWithLifecycle()
    val canvasStatus by vm.canvasStatus.collectAsStateWithLifecycle()
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    val volume by vm.volume.collectAsStateWithLifecycle()
    val fontMessages by vm.fontMessages.collectAsStateWithLifecycle()

    val look = remember { LookState(DefaultLook) }
    val clock = remember { PositionClock(vm.playback) }
    LaunchedEffect(clock) { clock.run() }

    var panel by remember { mutableStateOf(Panel.Lyrics) }
    var immersive by remember { mutableStateOf(false) }
    var sheetOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    val hasSession by vm.hasCanvasSession.collectAsStateWithLifecycle()
    var failedUrl by remember { mutableStateOf<String?>(null) }
    // No lyrics for this song, or the lyrics panel is hidden: the picture takes the whole screen and the player
    // stays at the bottom left, as in Velours. (While lyrics are still loading the normal layout stays put.)
    val noLyrics = panel == Panel.Lyrics && lyrics is LyricsUi.None
    // "Uncropped album art" shows the whole cover as a card, so the (always cropped) Canvas video is not used then.
    val videoUrl = canvasUrl?.takeIf { it != failedUrl && !settings.artUncropped }
    // A light cover can be kept dark: same cover, dark theme, accent from its darker colours. A Canvas video is
    // always shown on the dark theme too, as in Velours.
    val coverLook = if (settings.forceDark || videoUrl != null) cover?.darkAlternative ?: cover?.look else cover?.look
    // Switch the ink at the midpoint of the background fade so text never sits on the wrong tone for long.
    val wantLight = coverLook?.light ?: false
    LaunchedEffect(wantLight) {
        if (Ink.light != wantLight) {
            delay(350)
            Ink.light = wantLight
        }
    }
    DisposableEffect(Unit) { onDispose { Ink.light = false; Ink.videoOn = false } }
    SideEffect { Ink.videoOn = videoUrl != null }
    // A Canvas video changes the background instantly, as in Velours; plain covers keep the 0.8 s colour fade.
    LaunchedEffect(coverLook, videoUrl != null) { look.animateTo(coverLook ?: DefaultLook, instant = videoUrl != null) }
    LaunchedEffect(panel) { vm.setQueueWanted(panel == Panel.Queue) }

    // Idle: after a few seconds of no touch (while playing) the controls fade away and the title, artist and
    // seek bar glide down to the bottom edge. Any touch brings everything back.
    var calm by remember { mutableStateOf(false) }
    var poke by remember { mutableIntStateOf(0) }
    LaunchedEffect(poke, modes.isPlaying, sheetOpen, settingsOpen, settings.autoHide, track.trackId) {
        calm = false
        if (settings.autoHide && modes.isPlaying && !sheetOpen && !settingsOpen && track.trackId.isNotEmpty()) {
            delay(IDLE_MS)
            calm = true
        }
    }
    val calmNow = rememberUpdatedState(calm)
    // A touch that wakes the screen must not also act on whatever lies under it (e.g. seek via a lyric line).
    var wokeAt by remember { mutableLongStateOf(0L) }
    val calmP by animateFloatAsState(
        if (calm) 1f else 0f,
        tween(if (calm) 700 else 350, easing = FastOutSlowInEasing),
        label = "calm",
    )
    val calmProgress: () -> Float = { calmP }

    SideEffect { Ink.shadowsOn = settings.shadows }
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(settings.keepAwake) {
        view.keepScreenOn = settings.keepAwake
        onDispose { view.keepScreenOn = false }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(enabled = settingsOpen || sheetOpen || immersive) {
        when {
            settingsOpen -> settingsOpen = false
            sheetOpen -> sheetOpen = false
            else -> immersive = false
        }
    }

    val windowSize = LocalWindowInfo.current.containerSize
    val landscape = windowSize.width >= windowSize.height
    val uncropped = settings.artUncropped
    // Full-screen Canvas only makes sense for an actual video; a 640px cover stretched over a landscape screen is
    // just a blur.
    val canvasFull = landscape && !uncropped && settings.canvasFullscreen && videoUrl != null
    // hideContent: the right pane (lyrics/queue) is hidden. Full-screen Canvas keeps the lyrics visible.
    val hideContent = immersive || panel == Panel.None || noLyrics
    // The picture fills the whole screen (never in uncropped mode, where the cover is a card instead).
    val backdropFull = !uncropped && (hideContent || canvasFull)
    val density = LocalDensity.current
    // Portrait: the cover area height, capped so there is room for the lyrics.
    val portraitArtPx = minOf(windowSize.width.toFloat(), windowSize.height * 0.42f)
    val topInsetPx = WindowInsets.safeDrawing.getTop(density)

    fun toggle(target: Panel) {
        panel = if (panel == target) Panel.None else target
    }

    val statusText = when {
        settings.artUncropped && settings.canvasEnabled -> "Uncropped album art is on, so the Canvas video is not shown."
        canvasStatus == CanvasStatus.Playing && canvasUrl != null && canvasUrl == failedUrl ->
            "This video could not be played, showing cover art."
        else -> when (canvasStatus) {
            CanvasStatus.Off -> "Canvas is off. Cover art is shown."
            CanvasStatus.NotConfigured -> "Canvas needs a Spotify session. Add your Spotify session below, or set a service URL you host (see CANVAS.md)."
            CanvasStatus.SessionExpired -> "Your Spotify web session expired. Add a fresh sp_dc below."
            CanvasStatus.Searching -> "Looking for this track's Canvas..."
            CanvasStatus.Playing -> "Playing this track's Canvas."
            CanvasStatus.NoCanvas -> "This track has no Canvas. Showing cover art."
            CanvasStatus.Unreachable -> "Canvas service unreachable or returned an error. Showing cover art."
        }
    }

    val statusColor = when {
        settings.artUncropped && settings.canvasEnabled -> Color(0xFF9CA3AF)
        canvasStatus == CanvasStatus.Playing && canvasUrl != null && canvasUrl == failedUrl -> Color(0xFFF87171)
        canvasStatus == CanvasStatus.Playing -> Color(0xFF4ADE80)
        canvasStatus == CanvasStatus.Searching -> Color(0xFFFBBF24)
        canvasStatus == CanvasStatus.Unreachable || canvasStatus == CanvasStatus.SessionExpired -> Color(0xFFF87171)
        else -> Color(0xFF9CA3AF)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(DefaultLook.bgDeep)
            .focusRequester(focus)
            .focusable()
            .longPress(enabled = !sheetOpen && !settingsOpen) { sheetOpen = true }
            .pointerInput(Unit) {
                // Watches every touch (without consuming) to restart the idle timer.
                var last = 0L
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        val now = android.os.SystemClock.uptimeMillis()
                        if (calmNow.value) wokeAt = now
                        if (calmNow.value || now - last > 400) { last = now; poke++ }
                    }
                }
            }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.Spacebar -> { vm.togglePlay(); true }
                    Key.L -> { toggle(Panel.Lyrics); true }
                    Key.Q -> { toggle(Panel.Queue); true }
                    Key.F -> { immersive = !immersive; true }
                    Key.V -> { vm.settings.setCanvasEnabled(!settings.canvasEnabled); true }
                    Key.S -> { if (!settingsOpen) sheetOpen = !sheetOpen; true }
                    Key.Escape -> if (settingsOpen) { settingsOpen = false; true } else if (sheetOpen) { sheetOpen = false; true } else if (immersive) { immersive = false; true } else false
                    else -> false
                }
            },
    ) {
        // One colour for the word glow and the settings sheet: the cover's accent, or white when tint is off.
        val glowColor = if (settings.accentTint) look.accent else TextPrimary
        MediaBackdrop(
            art = cover?.image, videoUrl = videoUrl, playing = modes.isPlaying, look = look, landscape = landscape,
            full = backdropFull, tint = settings.accentTint, light = Ink.light, portraitArtPx = portraitArtPx,
            showPicture = !uncropped,
            yBias = if (canvasFull) settings.canvasYOffset else 0f,
            veil = canvasFull && settings.canvasLyricsShadow,
            ambientMode = settings.ambientMode,
            blurRadius = settings.ambientBlur,
        ) { failedUrl = videoUrl }

        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (track.trackId.isEmpty()) {
                EmptyState(issue, onLogout)
            } else {
                val player: @Composable () -> Unit = {
                    PlayerBlock(vm, track, modes, clock, panel, ::toggle, calmProgress)
                }
                val glow = if (settings.glow) glowColor else null
                val seekFromLyrics: (Long) -> Unit = { ms -> if (android.os.SystemClock.uptimeMillis() - wokeAt > WAKE_GUARD_MS) vm.seek(ms) }
                val right: @Composable () -> Unit = { RightPane(vm, panel, lyrics, queue, clock, settings.lyricsScale, glow, seekFromLyrics, if (landscape) 40.dp else 72.dp) }
                val art = cover?.image
                // Volume sits at the top left and fades with the other controls when idle (a wake touch never changes it).
                if (volume != null) {
                    VolumeControl(
                        percent = volume!!,
                        onChange = vm::setVolume,
                        enabled = { calmP < 0.5f && android.os.SystemClock.uptimeMillis() - wokeAt > WAKE_GUARD_MS },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = if (landscape) 40.dp else 24.dp, top = if (landscape) 24.dp else 12.dp)
                            .graphicsLayer { alpha = 1f - calmProgress() },
                    )
                }
                if (landscape) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(48.dp),
                    ) {
                        // On tablets the left half is very wide; keep the player a compact block (about a third of a 1280dp
                        // screen), as in Velours, instead of stretching title, seek bar and controls across it.
                        Column(Modifier.weight(0.42f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                            if (uncropped && !hideContent) {
                                // The whole cover as a card in whatever height the player leaves free.
                                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                                    CoverCard(art, minOf(maxWidth, maxHeight, PLAYER_MAX_WIDTH), Modifier.align(Alignment.BottomStart))
                                }
                                Spacer(Modifier.height(16.dp))
                            }
                            Box(Modifier.widthIn(max = PLAYER_MAX_WIDTH)) { player() }
                        }
                        // With no right pane the player keeps its compact width at the bottom left.
                        if (!hideContent) {
                            Box(Modifier.weight(0.58f).fillMaxHeight().offset(x = -GLOW_ROOM)) { right() }
                        } else if (uncropped) {
                            // Lyrics hidden: the cover takes the right side, large and centred.
                            BoxWithConstraints(Modifier.weight(0.58f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                CoverCard(art, minOf(maxWidth, maxHeight))
                            }
                        } else {
                            Spacer(Modifier.weight(0.58f))
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
                        if (uncropped) {
                            val widthDp = with(density) { windowSize.width.toDp() } - 48.dp
                            val heightDp = with(density) { windowSize.height.toDp() }
                            if (hideContent) {
                                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    CoverCard(art, minOf(maxWidth, maxHeight))
                                }
                            } else {
                                // The whole cover first, then the lyrics below it.
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    CoverCard(art, minOf(widthDp, heightDp * 0.38f))
                                }
                                Spacer(Modifier.height(12.dp))
                                Box(Modifier.weight(1f).fillMaxWidth().offset(x = -GLOW_ROOM)) { right() }
                            }
                        } else {
                            // Leave the cover's area (minus the padding already applied above) free of lyrics.
                            val artGap = if (hideContent) 0.dp else with(density) { (portraitArtPx - topInsetPx).toDp() - 16.dp }.coerceAtLeast(0.dp)
                            Spacer(Modifier.height(artGap))
                            Box(Modifier.weight(1f).fillMaxWidth().offset(x = -GLOW_ROOM)) { if (!hideContent) right() }
                        }
                        Spacer(Modifier.height(12.dp))
                        player()
                    }
                }
            }
        }

        // SheetActions is remembered so the same instance is reused across recompositions.
        // Lambdas that mutate local state (failedUrl, sheetOpen) safely capture the MutableState
        // box by reference — Kotlin var closures always write to the current backing state.
        val sheetActions = remember(vm, context) {
            SheetActions(
                onCanvas = { vm.settings.setCanvasEnabled(it); failedUrl = null },
                onCanvasUrl = { vm.settings.setCanvasUrl(it); failedUrl = null },
                onCanvasSource = { vm.settings.setCanvasUseService(it); failedUrl = null },
                onSpotifyLyrics = vm.settings::setSpotifyLyrics,
                onLyricsSource = vm.settings::setLyricsUseService,
                onLyricsUrl = vm.settings::setLyricsUrl,
                onCanvasFullscreen = vm.settings::setCanvasFullscreen,
                onCanvasYOffset = vm.settings::setCanvasYOffset,
                onAmbientMode = vm.settings::setAmbientMode,
                onAmbientBlur = vm.settings::setAmbientBlur,
                onCanvasLyricsShadow = vm.settings::setCanvasLyricsShadow,
                onArtUncropped = vm.settings::setArtUncropped,
                onGlow = vm.settings::setGlow,
                onAccent = vm.settings::setAccentTint,
                onAwake = vm.settings::setKeepAwake,
                onAutoHide = vm.settings::setAutoHide,
                onShadows = vm.settings::setShadows,
                onForceDark = vm.settings::setForceDark,
                onAppFont = { vm.applyFont(false, it) },
                onLyricsFont = { vm.applyFont(true, it) },
                onScale = vm.settings::setLyricsScale,
                onVolume = vm::setVolume,
                onOpenSpotify = {
                    try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://open.spotify.com"))) } catch (_: android.content.ActivityNotFoundException) { }
                },
                onPasteClipboard = {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    vm.saveCanvasSession(text)
                },
                onSignOut = vm::clearCanvasSession,
                onPasteSession = vm::saveCanvasSession,
                onShowIntro = { sheetOpen = false; settingsOpen = false; onShowIntro() },
                onLogout = { sheetOpen = false; settingsOpen = false; onLogout() },
                onOpenSettings = { sheetOpen = false; settingsOpen = true },
                onClose = { sheetOpen = false },
            )
        }
        SettingsSheet(
            visible = sheetOpen,
            landscape = landscape,
            settings = settings,
            canvasStatus = statusText,
            statusColor = statusColor,
            volume = volume,
            hasSession = hasSession,
            appFontMessage = fontMessages.app,
            lyricsFontMessage = fontMessages.lyrics,
            accent = glowColor,
            actions = sheetActions,
        )
        SettingsScreen(
            visible = settingsOpen,
            settings = settings,
            canvasStatus = statusText,
            statusColor = statusColor,
            volume = volume,
            hasSession = hasSession,
            appFontMessage = fontMessages.app,
            lyricsFontMessage = fontMessages.lyrics,
            accent = glowColor,
            actions = sheetActions,
            onBack = { settingsOpen = false },
        )

    }
}

/**
 * The picture (cover art or Canvas) sits at the left and dissolves at both sides into tones taken from the
 * cover's own edges, so art, background and lyrics read as one surface. A veil keeps the lyrics legible and
 * flips to a light wash for bright covers. With [full] set (no lyrics, or hidden) the picture spreads over the
 * whole screen instead. Portrait stacks the square cover over the veil.
 */
@Composable
private fun MediaBackdrop(
    art: ImageBitmap?,
    videoUrl: String?,
    playing: Boolean,
    look: LookState,
    landscape: Boolean,
    full: Boolean,
    tint: Boolean,
    light: Boolean,
    portraitArtPx: Float,
    /** False in "uncropped" mode: no picture at all, just the ambient colours (the cover is shown as a card). */
    showPicture: Boolean,
    /** Which part of a cropped picture stays in view: -1 = top, 0 = centre, +1 = bottom. */
    yBias: Float,
    /** Darken the lyrics side while the Canvas fills the screen, so the lyrics stay readable over the video. */
    veil: Boolean,
    /** How the Canvas background is blurred (GPU, CPU, or a hybrid of both). */
    ambientMode: AmbientMode,
    /** GPU blur radius of the Canvas background; the CPU mode maps it to a matching strength. */
    blurRadius: Float,
    onVideoFailed: () -> Unit,
) {
    // 0 = square picture blended into the background, 1 = picture over the whole screen.
    // With a Canvas video the picture changes instantly, as in Velours; the cover-only spread still eases.
    val spreadState = animateFloatAsState(
        if (full) 1f else 0f,
        if (videoUrl != null) snap() else tween(900, easing = FastOutSlowInEasing),
        label = "spread",
    )
    // Velours' canvas background: a 24 px copy of the video frame, blown up, blurred, more saturated and darker, so
    // the screen takes the video's own colours (grey for a black-and-white video) and the picture fades into it.
    // Read while drawing, not while composing, so a new frame never triggers a recomposition.
    val ambient = remember(videoUrl) { mutableStateOf<ImageBitmap?>(null) }
    // CPU-prepared frames are the base in CPU and hybrid modes; the GPU blur runs in GPU mode (full radius) and hybrid
    // mode (a lighter pass that smooths the banding the CPU frames can show).
    val cpuBase = ambientMode != AmbientMode.Gpu
    val gpuRadius = when (ambientMode) {
        AmbientMode.Gpu -> blurRadius
        AmbientMode.Hybrid -> (blurRadius * 0.35f).coerceAtLeast(20f)
        AmbientMode.Cpu -> 0f
    }
    val screen = LocalWindowInfo.current.containerSize
    val videoShown = remember(videoUrl) { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().drawBehind {
            // The video background covers the whole screen; painting this underneath it would only waste fill rate.
            if (landscape && showPicture && videoUrl != null && ambient.value != null) return@drawBehind
            if (landscape) {
                drawRect(
                    Brush.horizontalGradient(
                        0f to look.left,
                        0.5f to look.right,
                        1f to lerp(look.right, look.bgDeep, 0.5f),
                    ),
                )
            } else if (!showPicture) {
                drawRect(Brush.verticalGradient(0f to look.left, 0.55f to look.right, 1f to look.bgDeep))
            } else {
                drawRect(look.bgDeep)
            }
        },
    ) {
        if (landscape && showPicture && videoUrl != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    // GPU mode: a real blur on the tiny frame blown up to the screen gives smooth, band-free colour.
                    .graphicsLayer { if (gpuRadius > 0f && SoftShadowSupported) renderEffect = BlurEffect(gpuRadius, gpuRadius, TileMode.Clamp) }
                    .drawBehind {
                        val frame = ambient.value ?: return@drawBehind
                        if (cpuBase) {
                            // Already blurred and baked when it was stored: one plain image draw.
                            drawImage(frame, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Low)
                            return@drawBehind
                        }
                        drawImage(
                            frame,
                            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                            filterQuality = FilterQuality.High,
                            colorFilter = ColorFilter.colorMatrix(AmbientFilter),
                        )
                        // Velours' grain layer: an even dark veil plus a deeper one away from the lyrics.
                        drawRect(Color.Black.copy(alpha = 0.34f))
                        drawRect(
                            Brush.radialGradient(
                                0.25f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.55f),
                                center = Offset(size.width * 0.28f, size.height * 0.5f),
                                radius = size.width * 0.8f,
                            ),
                        )
                    },
            )
        }
        if (showPicture) Box(
            Modifier
                // The video is scaled to fill-and-crop its box; without this it spills past the cover area.
                .clipToBounds()
                .then(
                    if (landscape) {
                        Modifier
                            .fillMaxHeight()
                            .layout { measurable, c ->
                                val h = c.maxHeight
                                // Square on a phone; on wide tablets cap it so the cover stops where the lyrics begin
                                // instead of showing through behind them.
                                val blended = minOf(h, (c.maxWidth * 0.56f).toInt())
                                val w = (blended + (c.maxWidth - blended) * spreadState.value).toInt()
                                val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                                layout(w, h) { placeable.place(0, 0) }
                            }
                            .then(if (videoUrl == null || ambientMode != AmbientMode.Cpu) Modifier.feather { spreadState.value } else Modifier)
                    } else {
                        // Portrait: the cover is a fixed-height block at the top (grows to the whole screen when
                        // the lyrics are hidden), so the lyrics below never sit on top of it.
                        Modifier.layout { measurable, c ->
                            val h = (portraitArtPx + (c.maxHeight - portraitArtPx) * spreadState.value).toInt()
                            val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, h))
                            layout(c.maxWidth, h) { placeable.place(0, 0) }
                        }
                    },
                ),
        ) {
            // Not drawn once the video is showing: a second full-size picture under it only costs fill rate.
            Crossfade(art, animationSpec = tween(700), label = "backdropArt") { img ->
                if (img != null && !videoShown.value) {
                    Image(
                        img, null, Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        alignment = if (landscape) BiasAlignment(0f, yBias) else Alignment.TopCenter,
                    )
                }
            }
            if (videoUrl != null) CanvasVideo(videoUrl, playing, onVideoFailed, Modifier.fillMaxSize(), yBias = yBias, onAmbient = { ambient.value = it.asImageBitmap() }, onShown = { videoShown.value = it }, cpuBlurRadius = if (cpuBase) cpuBlurRadius(blurRadius) else 0)
            if (landscape && videoUrl != null && ambientMode == AmbientMode.Cpu) AmbientFade(ambient, { spreadState.value }, screen)
            if (!landscape) {
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        val deep = look.bgDeep
                        val t = spreadState.value
                        // Cover only: its lower edge melts into the background, where the lyrics start.
                        if (t < 1f) {
                            drawRect(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.55f to deep.copy(alpha = 0.10f * (1f - t)),
                                    1f to deep.copy(alpha = 1f - t),
                                ),
                            )
                        }
                        // Cover over the whole screen: darken the bottom for the player.
                        if (t > 0f) {
                            drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to deep.copy(alpha = 0.88f * t)))
                        }
                    },
                )
            }
        }
        if (landscape) {
            // Above the picture, full width, so nothing has a visible seam.
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val deep = look.bgDeep
                    val t = if (showPicture) spreadState.value else 0f
                    val blendAmount = 1f - t
                    if (!showPicture) {
                        // No picture to shade, and no accent wash: the tone gradient behind is all there is.
                        return@drawBehind
                    }
                    // Veil over the lyrics side: keeps text legible where the art is still fading out.
                    // Not over a video: the picture stays clean, like Velours (the blend itself does the fading).
                    if (blendAmount > 0f && videoUrl == null) {
                        drawRect(
                            Brush.horizontalGradient(
                                0.30f to Color.Transparent,
                                0.50f to deep.copy(alpha = (if (light) 0.50f else 0.38f) * blendAmount),
                                1f to deep.copy(alpha = 0.20f * blendAmount),
                            ),
                        )
                    }
                    // Full-screen Canvas: one smooth veil across the whole width (no hard edge anywhere), strongest
                    // over the lyrics, so they stay readable on top of the moving video.
                    if (veil && t > 0f) {
                        drawRect(
                            Brush.horizontalGradient(
                                0.30f to Color.Transparent,
                                0.46f to deep.copy(alpha = 0.50f * t),
                                0.70f to deep.copy(alpha = 0.66f * t),
                                1f to deep.copy(alpha = 0.58f * t),
                            ),
                        )
                    }
                    // A video is shown as it is. Plain cover art gets a low shade along the bottom so the
                    // player stays readable once the picture fills the screen.
                    if (videoUrl != null) return@drawBehind
                    drawRect(Brush.verticalGradient(0.45f to Color.Transparent, 1f to deep.copy(alpha = if (light) 0.80f else 0.72f)))
                },
            )
        }
    }
}

/**
 * The whole album cover, uncropped, as a rounded card with a soft shadow, the way regular music players show it. It
 * fits inside a square of [size] whatever the image's shape, and crossfades when the track changes.
 */
@Composable
private fun CoverCard(art: ImageBitmap?, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.05f)
    Box(
        modifier
            .size(size)
            .shadow(28.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f)),
    ) {
        Crossfade(art, animationSpec = tween(500), label = "coverCard") { img ->
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}

/**
 * CPU mode only: fades a playing video into the background without an offscreen layer. The background image itself is
 * drawn over the video's right half with a rising opacity (Velours' mask curve), so the video dissolves into exactly
 * what lies behind it: one shader draw instead of rendering the whole pane to a buffer on every video frame.
 */
@Composable
private fun AmbientFade(ambient: State<ImageBitmap?>, spread: () -> Float, screen: IntSize) {
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val frame = ambient.value
            val visible = spread()
            if (frame == null || visible >= 1f || screen.width == 0) {
                onDrawBehind { }
            } else {
                val bmp = frame.asAndroidBitmap()
                val image = android.graphics.BitmapShader(bmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                image.setLocalMatrix(android.graphics.Matrix().apply { setScale(screen.width / bmp.width.toFloat(), screen.height / bmp.height.toFloat()) })
                // How much of the video is still visible at each stop; the fade is 1 - that.
                val stops = floatArrayOf(0f, 0.50f, 0.59f, 0.68f, 0.78f, 0.88f, 0.97f, 1f)
                val seen = floatArrayOf(1f, 1f, 0.80f, 0.55f, 0.28f, 0.08f, 0f, 0f)
                val colors = IntArray(stops.size) { i ->
                    android.graphics.Color.argb(((1f - seen[i]) * (1f - visible) * 255f).toInt(), 0, 0, 0)
                }
                val fade = android.graphics.LinearGradient(0f, 0f, size.width, 0f, colors, stops, android.graphics.Shader.TileMode.CLAMP)
                val brush = ShaderBrush(android.graphics.ComposeShader(image, fade, android.graphics.PorterDuff.Mode.DST_IN))
                onDrawBehind { drawRect(brush) }
            }
        },
    )
}

/** Saturation x1.6 and brightness x0.6, the filter Velours puts on the blurred video background. */
private val AmbientFilter = ColorMatrix().apply {
    setToSaturation(1.6f)
    timesAssign(ColorMatrix(floatArrayOf(0.6f, 0f, 0f, 0f, 0f, 0f, 0.6f, 0f, 0f, 0f, 0f, 0f, 0.6f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
}

/**
 * Fades the content out toward its right edge so it dissolves into whatever is behind it; [spread] 1 removes the
 * fade. The curve is Velours' scene mask: solid over the left half, then a long, smooth fade to nothing, so there
 * is no visible edge. The left edge is never touched.
 */
private fun Modifier.feather(spread: () -> Float): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val keep = spread()
        if (keep >= 1f) return@drawWithContent
        // Opacity at each stop, easing back to 1 as the picture spreads over the screen.
        fun a(v: Float) = Color.Black.copy(alpha = v + (1f - v) * keep)
        drawRect(
            Brush.horizontalGradient(
                0f to Color.Black,
                0.50f to Color.Black,
                0.59f to a(0.80f),
                0.68f to a(0.55f),
                0.78f to a(0.28f),
                0.88f to a(0.08f),
                0.97f to a(0f),
                1f to a(0f),
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/**
 * Long press anywhere opens quick settings. Watches in the Initial pass so a lyric row's own click handler
 * cannot swallow the touch, and consumes the rest of the gesture once it fires so the release is not also a tap.
 */
private fun Modifier.longPress(enabled: Boolean, onLongPress: () -> Unit): Modifier =
    if (!enabled) this else pointerInput(onLongPress) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val finished = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        ?: return@withTimeoutOrNull true
                    if (!change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        return@withTimeoutOrNull true
                    }
                }
                @Suppress("UNREACHABLE_CODE") true
            }
            if (finished == null) {
                onLongPress()
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }

@Composable
private fun RightPane(
    vm: AppViewModel,
    panel: Panel,
    lyrics: LyricsUi,
    queue: List<QueueItem>,
    clock: PositionClock,
    scale: Float,
    glow: Color?,
    onSeek: (Long) -> Unit,
    fadeTop: androidx.compose.ui.unit.Dp,
) {
    val widthDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    // Lyrics grow with the screen: 38sp up to ~1000dp wide, then proportionally (capped) on tablets.
    val wide = if (widthDp >= 900.dp) (widthDp.value / 1000f).coerceIn(1f, 1.3f) else 1f
    val fontSize = (if (widthDp >= 900.dp) 38.sp else 28.sp) * wide * scale
    AnimatedContent(
        targetState = panel,
        transitionSpec = {
            (fadeIn(tween(300)) + slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 12 }) togetherWith
                fadeOut(tween(200))
        },
        label = "rightPane",
    ) { p ->
        when (p) {
            Panel.Queue -> QueuePanel(queue, vm::thumbnail, Modifier.fillMaxSize())
            Panel.Lyrics -> when (val l = lyrics) {
                is LyricsUi.Ready -> LyricsPane(l.lyrics, clock, fontSize, glow, onSeek, Modifier.fillMaxSize(), fadeTop)
                LyricsUi.Loading -> Hint("Loading lyrics")
                LyricsUi.None -> Hint("No lyrics for this song")
            }
            Panel.None -> Box(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        BasicText(text, style = TextStyle(color = TextMuted, fontSize = 20.sp, fontWeight = FontWeight.Medium))
    }
}

/**
 * Title, artist, progress and controls, stacked at the bottom-left like Spotify's full-screen view.
 * [calm] runs 0..1; at 1 the controls are gone and the rest has glided down into their place.
 */
@Composable
private fun PlayerBlock(
    vm: AppViewModel,
    track: TrackInfo,
    modes: Modes,
    clock: PositionClock,
    panel: Panel,
    onToggle: (Panel) -> Unit,
    calm: () -> Float,
) {
    var controlsH by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().graphicsLayer { translationY = calm() * controlsH }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            AnimatedContent(
                targetState = track,
                transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(200)) },
                modifier = Modifier.weight(1f),
                label = "trackInfo",
            ) { t ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            t.title,
                            modifier = Modifier.weight(1f, fill = false),
                            style = TextStyle(
                                color = TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.6).sp,
                            ).inkShadow(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (t.explicit) {
                            Box(
                                Modifier
                                    .padding(start = 8.dp, top = 3.dp)
                                    .size(15.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(TextPrimary.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText("E", style = TextStyle(Color.Black.copy(alpha = 0.75f), 10.sp, FontWeight.Bold))
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        t.artists,
                        style = TextStyle(color = TextMuted, fontSize = 16.sp).inkShadow(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            EqBadge(modes.isPlaying, Modifier.padding(start = 12.dp, bottom = 6.dp))
        }
        Spacer(Modifier.height(14.dp))
        ProgressBar(clock, track.durationMs, vm::seek)
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { controlsH = it.height }
                .graphicsLayer {
                    val p = calm()
                    alpha = 1f - p
                    translationY = p * 10.dp.toPx()
                    scaleX = 1f - 0.03f * p
                    scaleY = scaleX
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f)
                }
                .blockTouchesWhile { calm() > 0.5f },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Controls(modes, vm::togglePlay, vm::next, vm::previous, vm::toggleShuffle, vm::cycleRepeat)
            Spacer(Modifier.weight(1f))
            IconAction(
                Glyph.Quote, "Lyrics", 22.dp,
                { if (panel == Panel.Lyrics) TextPrimary else TextMuted },
                { onToggle(Panel.Lyrics) }, hit = 44.dp, selected = panel == Panel.Lyrics,
            )
            IconAction(
                Glyph.Queue, "Queue", 22.dp,
                { if (panel == Panel.Queue) TextPrimary else TextMuted },
                { onToggle(Panel.Queue) }, hit = 44.dp, selected = panel == Panel.Queue,
            )
        }
    }
}

/** While hidden, controls must not react: the first touch only wakes the screen up. */
private fun Modifier.blockTouchesWhile(blocked: () -> Boolean): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (blocked()) event.changes.forEach { it.consume() }
        }
    }
}

@Composable
private fun EmptyState(issue: ConnectionIssue, onLogout: () -> Unit) {
    val message = when (issue) {
        ConnectionIssue.NoDevice, ConnectionIssue.None -> "Nothing is playing. Start a song in Spotify on any device."
        ConnectionIssue.Offline -> "Can't reach Spotify. Check your connection."
        ConnectionIssue.RateLimited -> "Spotify asked us to slow down. Retrying shortly."
        ConnectionIssue.QuotaExceeded -> "Spotify's request quota is used up for now. This feature is temporarily unavailable."
        ConnectionIssue.NeedsLogin -> "Your session expired. Log in again."
        ConnectionIssue.Forbidden -> "Spotify refused this request. Playback control needs Premium and an allowed account."
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        BasicText(message, style = TextStyle(color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Medium))
        Spacer(Modifier.height(20.dp))
        Box(Modifier.clickableNoRipple(onLogout)) { Pill("Log out") }
    }
}

