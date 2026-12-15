package app.spotwall.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import app.spotwall.AppViewModel
import app.spotwall.LyricsUi
import app.spotwall.spotify.ConnectionIssue
import app.spotwall.spotify.TrackInfo

private enum class Panel { Lyrics, Queue, None }

@Composable
fun NowPlayingScreen(vm: AppViewModel, onLogout: () -> Unit) {
    val track by vm.track.collectAsStateWithLifecycle()
    val modes by vm.modes.collectAsStateWithLifecycle()
    val cover by vm.cover.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()
    val issue by vm.issue.collectAsStateWithLifecycle()

    val look = remember { LookState(DefaultLook) }
    val clock = remember { PositionClock(vm.playback) }
    LaunchedEffect(clock) { clock.run() }
    LaunchedEffect(cover) { look.animateTo(cover?.look ?: DefaultLook) }

    var panel by remember { mutableStateOf(Panel.Lyrics) }
    var fullArt by remember { mutableStateOf(false) }
    LaunchedEffect(panel) { vm.setQueueWanted(panel == Panel.Queue) }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(enabled = fullArt) { fullArt = false }

    val windowSize = LocalWindowInfo.current.containerSize
    val landscape = windowSize.width >= windowSize.height

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    Brush.verticalGradient(listOf(look.bg, look.bgDeep)),
                )
            }
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.Spacebar -> { vm.togglePlay(); true }
                    Key.L -> { panel = if (panel == Panel.Lyrics) Panel.None else Panel.Lyrics; true }
                    Key.Q -> { panel = if (panel == Panel.Queue) Panel.None else Panel.Queue; true }
                    Key.F -> { fullArt = !fullArt; true }
                    Key.Escape -> if (fullArt) { fullArt = false; true } else false
                    else -> false
                }
            }
            .safeDrawingPadding(),
    ) {
        if (!track.trackId.isEmpty()) {
            if (landscape) {
                Row(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    Box(Modifier.weight(0.46f).fillMaxHeight()) {
                        PlayerColumn(vm, track, modes, cover?.image, look, clock, panel, fullArt, onToggleLyrics = { panel = if (panel == Panel.Lyrics) Panel.None else Panel.Lyrics }, onToggleQueue = { panel = if (panel == Panel.Queue) Panel.None else Panel.Queue })
                    }
                    if (!fullArt) {
                        Box(Modifier.weight(0.54f).fillMaxHeight()) {
                            RightPane(vm, panel, lyrics, queue, clock)
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Box(Modifier.weight(if (panel == Panel.None || fullArt) 1f else 0.5f)) {
                        PlayerColumn(vm, track, modes, cover?.image, look, clock, panel, fullArt, onToggleLyrics = { panel = if (panel == Panel.Lyrics) Panel.None else Panel.Lyrics }, onToggleQueue = { panel = if (panel == Panel.Queue) Panel.None else Panel.Queue })
                    }
                    if (panel != Panel.None && !fullArt) {
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.weight(0.5f)) { RightPane(vm, panel, lyrics, queue, clock) }
                    }
                }
            }
        } else {
            EmptyState(issue, onLogout)
        }
    }
}

@Composable
private fun RightPane(
    vm: AppViewModel,
    panel: Panel,
    lyrics: LyricsUi,
    queue: List<app.spotwall.spotify.QueueItem>,
    clock: PositionClock,
) {
    val widthDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val fontSize = if (widthDp >= 900.dp) 34.sp else 26.sp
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
                is LyricsUi.Ready -> LyricsPane(l.lyrics, clock, fontSize, vm::seek, Modifier.fillMaxSize())
                LyricsUi.Loading -> Hint("Loading lyrics")
                LyricsUi.None -> Hint("No lyrics for this song")
            }
            Panel.None -> Box(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicText(text, style = TextStyle(color = TextMuted, fontSize = 18.sp))
    }
}

@Composable
private fun PlayerColumn(
    vm: AppViewModel,
    track: TrackInfo,
    modes: app.spotwall.spotify.Modes,
    art: androidx.compose.ui.graphics.ImageBitmap?,
    look: LookState,
    clock: PositionClock,
    panel: Panel,
    fullArt: Boolean,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Cover(art, look, Modifier.widthIn(max = if (fullArt) 640.dp else 460.dp))
        }
        Spacer(Modifier.height(16.dp))
        AnimatedContent(
            targetState = track,
            transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(200)) },
            label = "trackInfo",
        ) { t ->
            Column {
                BasicText(
                    t.title,
                    style = TextStyle(color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                BasicText(
                    t.artists,
                    style = TextStyle(color = TextMuted, fontSize = 16.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        ProgressBar(clock, track.durationMs, look, vm::seek)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            EqBadge(modes.isPlaying, look, Modifier.padding(end = 8.dp))
            Spacer(Modifier.weight(1f))
            Controls(modes, look, vm::togglePlay, vm::next, vm::previous, vm::toggleShuffle, vm::cycleRepeat)
            Spacer(Modifier.weight(1f))
            IconAction(Glyph.Lyrics, "Lyrics", 22.dp, { if (panel == Panel.Lyrics) look.accent else TextMuted }, onToggleLyrics)
            IconAction(Glyph.Queue, "Queue", 22.dp, { if (panel == Panel.Queue) look.accent else TextMuted }, onToggleQueue)
        }
    }
}

@Composable
private fun Cover(art: androidx.compose.ui.graphics.ImageBitmap?, look: LookState, modifier: Modifier) {
    AnimatedContent(
        targetState = art,
        transitionSpec = { fadeIn(tween(450)) togetherWith fadeOut(tween(450)) },
        label = "cover",
        modifier = modifier,
    ) { img ->
        Box(
            Modifier
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.06f)),
        ) {
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
