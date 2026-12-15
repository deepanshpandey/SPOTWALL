package app.spotwall.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.spotwall.Links
import kotlinx.coroutines.launch

// The intro is always dark, whatever cover is playing, so it carries its own colours.
private val Paper = Color(0xFFF4F3F0)
private val InkMuted = Color(0xFFF4F3F0).copy(alpha = 0.66f)
private val InkFaint = Color(0xFFF4F3F0).copy(alpha = 0.42f)
private val Accent = DefaultLook.accent

private class Step(
    val glyph: Glyph,
    val title: String,
    val body: String,
    val points: List<String> = emptyList(),
    val link: Pair<String, String>? = null,
)

private val steps = listOf(
    Step(
        Glyph.Play,
        "Your music, full screen",
        "Spotwall turns what you're playing on Spotify into a now-playing display for a desk, a shelf or a wall. " +
            "Start a song on any device and it appears here.",
    ),
    Step(
        Glyph.Quote,
        "Lyrics and art that move with the song",
        "The cover art melts into the background, and the colours are picked from the cover itself.",
        listOf(
            "Synced lyrics, with a glow that travels word by word",
            "Light or dark, whichever suits the cover",
            "Pick your own fonts from Google Fonts",
        ),
    ),
    Step(
        Glyph.Next,
        "Simple to use",
        "There is almost nothing to learn.",
        listOf(
            "Long-press anywhere to open the settings",
            "Tap a lyric line to jump to it",
            "Leave it alone and the controls fade away, leaving the title, artist and seek bar",
            "Works in portrait, landscape and on tablets",
        ),
    ),
    Step(
        Glyph.Queue,
        "Canvas videos (optional)",
        "Spotify's looping artist videos can play behind the player. Spotify has no public API for them, " +
            "so this part is optional and unofficial.",
        listOf(
            "Use your own Spotify session, or point the app at a Canvas service",
            "Set it up whenever you like, in Settings",
            "The guide on GitHub has the steps and a ready-to-use service link",
        ),
        link = "Open the Canvas guide" to Links.CANVAS_GUIDE,
    ),
    Step(
        Glyph.Shuffle,
        "Connect Spotify",
        "Log in so Spotwall can see what's playing. Playback controls (play, pause, skip, volume) need Spotify Premium; " +
            "just watching and reading lyrics works on any account.",
    ),
)

/**
 * First-run walkthrough. The last step is the Spotify login (or "Done" when it was reopened from Settings).
 * It carries the project links so anyone can find the source, the Canvas guide and the credits.
 */
@Composable
fun Onboarding(
    configured: Boolean,
    loggedIn: Boolean,
    loginFailed: Boolean,
    onLogin: () -> Unit,
    onFinish: () -> Unit,
) {
    val pager = rememberPagerState { steps.size }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val last = pager.currentPage == steps.lastIndex

    fun go(page: Int) {
        scope.launch { pager.animateScrollToPage(page.coerceIn(0, steps.lastIndex)) }
    }

    BackHandler(enabled = pager.currentPage > 0 || loggedIn) {
        if (pager.currentPage > 0) go(pager.currentPage - 1) else onFinish()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF15181D), Color(0xFF0A0B0E))))
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(Accent.copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = size.maxDimension * 0.7f,
                    ),
                )
            }
            // Opaque and touch-absorbing, so nothing underneath reacts when this is shown over the player.
            .pointerInput(Unit) {},
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText("Spotwall", Modifier.weight(1f), style = TextStyle(InkMuted, 15.sp, FontWeight.SemiBold, letterSpacing = 0.4.sp))
                if (loggedIn) {
                    TextButton("Close", onFinish)
                } else if (!last) {
                    TextButton("Skip") { go(steps.lastIndex) }
                }
            }

            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
                StepPage(
                    step = steps[page],
                    isLast = page == steps.lastIndex,
                    configured = configured,
                    loginFailed = loginFailed,
                    onLink = uri::openUri,
                )
            }

            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (pager.currentPage > 0) TextButton("Back") { go(pager.currentPage - 1) }
                }
                Dots(steps.size, pager.currentPage)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    when {
                        !last -> Cta("Next") { go(pager.currentPage + 1) }
                        loggedIn -> Cta("Done", onClick = onFinish)
                        configured -> Cta("Log in with Spotify", onClick = onLogin)
                        else -> Cta("Continue", onClick = onFinish)
                    }
                }
            }
        }
    }
}

@Composable
private fun StepPage(
    step: Step,
    isLast: Boolean,
    configured: Boolean,
    loginFailed: Boolean,
    onLink: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // Phones held sideways are short; shrink the artwork and type a little so a page still fits.
        val compact = maxHeight < 430.dp
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val tile = if (compact) 56.dp else 88.dp
            Box(
                Modifier
                    .size(tile)
                    .clip(RoundedCornerShape(tile * 0.3f))
                    .background(Accent.copy(alpha = 0.14f))
                    .border(1.dp, Accent.copy(alpha = 0.28f), RoundedCornerShape(tile * 0.3f)),
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon(step.glyph, tile * 0.46f, { Accent }, shadow = false)
            }
            Spacer(Modifier.height(if (compact) 14.dp else 28.dp))
            BasicText(
                step.title,
                style = TextStyle(Paper, if (compact) 24.sp else 30.sp, FontWeight.Bold, letterSpacing = (-0.5).sp, textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(10.dp))
            BasicText(
                step.body,
                style = TextStyle(InkMuted, if (compact) 14.sp else 16.sp, lineHeight = if (compact) 20.sp else 23.sp, textAlign = TextAlign.Center),
            )
            if (step.points.isNotEmpty()) {
                Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    step.points.forEach { Point(it, compact) }
                }
            }
            step.link?.let { (label, url) ->
                Spacer(Modifier.height(18.dp))
                LinkPill(label) { onLink(url) }
            }
            if (isLast) LastStepExtras(configured, loginFailed, onLink)
        }
    }
}

@Composable
private fun Point(text: String, compact: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(Accent))
        Spacer(Modifier.size(12.dp))
        BasicText(text, style = TextStyle(Paper.copy(alpha = 0.9f), if (compact) 14.sp else 16.sp, lineHeight = if (compact) 20.sp else 23.sp))
    }
}

/** Setup help when no client ID is built in, a failure note, and the project links. */
@Composable
private fun LastStepExtras(configured: Boolean, loginFailed: Boolean, onLink: (String) -> Unit) {
    if (!configured) {
        Spacer(Modifier.height(18.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            BasicText("One-time setup needed", style = TextStyle(Paper, 15.sp, FontWeight.SemiBold))
            Spacer(Modifier.height(6.dp))
            BasicText(
                "This build has no Spotify Client ID. Create an app in the Spotify developer dashboard, add the redirect " +
                    "URI spotwall://callback, then put SPOTIFY_CLIENT_ID in local.properties and rebuild. The README on GitHub " +
                    "walks through it.",
                style = TextStyle(InkMuted, 13.sp, lineHeight = 19.sp),
            )
            Spacer(Modifier.height(12.dp))
            LinkPill("Spotify developer dashboard") { onLink(Links.SPOTIFY_DASHBOARD) }
        }
    }
    if (loginFailed) {
        Spacer(Modifier.height(14.dp))
        BasicText("Login failed. Please try again.", style = TextStyle(Color(0xFFF87171), 14.sp))
    }
    Spacer(Modifier.height(22.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LinkPill("GitHub") { onLink(Links.GITHUB) }
        LinkPill("Canvas guide") { onLink(Links.CANVAS_GUIDE) }
        LinkPill("Credits") { onLink(Links.CREDITS) }
    }
    Spacer(Modifier.height(14.dp))
    BasicText(
        "Open source and independent: not affiliated with or endorsed by Spotify.",
        style = TextStyle(InkFaint, 12.sp, textAlign = TextAlign.Center),
    )
}

@Composable
private fun Dots(count: Int, current: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val selected = i == current
            val width by animateDpAsState(if (selected) 22.dp else 7.dp, spring(stiffness = 500f), label = "dotWidth")
            val color by animateColorAsState(if (selected) Accent else Color.White.copy(alpha = 0.22f), label = "dotColor")
            Box(Modifier.size(width = width, height = 7.dp).clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun Cta(text: String, onClick: () -> Unit) {
    BasicText(
        text,
        modifier = Modifier
            .clip(CircleShape)
            .background(Accent)
            .clickableNoRipple(onClick)
            .padding(horizontal = 26.dp, vertical = 13.dp)
            .semantics { contentDescription = text },
        style = TextStyle(Color(0xFF101215), 15.sp, FontWeight.SemiBold),
    )
}

@Composable
private fun TextButton(text: String, onClick: () -> Unit) {
    BasicText(
        text,
        modifier = Modifier.clip(CircleShape).clickableNoRipple(onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        style = TextStyle(InkMuted, 15.sp, FontWeight.Medium),
    )
}

@Composable
private fun LinkPill(text: String, onClick: () -> Unit) {
    BasicText(
        text,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.09f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .clickableNoRipple(onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        style = TextStyle(Paper, 13.sp, FontWeight.Medium),
    )
}
