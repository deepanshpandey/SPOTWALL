package app.spotwall.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.spotwall.SettingsState

// The sheet is always dark glass, whatever the cover looks like, so it has its own fixed ink.
private val Text0 = Color(0xFFF4F3F0)
private val Text1 = Color(0xFFF4F3F0).copy(alpha = 0.64f)
private val Text2 = Color(0xFFF4F3F0).copy(alpha = 0.40f)
private val CardFill = Color.White.copy(alpha = 0.055f)
private val Line = Color.White.copy(alpha = 0.08f)
private val Danger = Color(0xFFF87171)

/**
 * Everything the sheet needs, so the caller owns state and the sheet stays a pure view.
 * @Stable tells Compose that equal instances have equal behaviour so the sheet can be skipped
 * when params haven't changed, preventing spurious recompositions that would cancel in-flight gestures.
 */
@androidx.compose.runtime.Stable
class SheetActions(
    val onCanvas: (Boolean) -> Unit,
    val onCanvasUrl: (String) -> Unit,
    val onCanvasSource: (Boolean) -> Unit,
    val onSpotifyLyrics: (Boolean) -> Unit,
    val onLyricsSource: (Boolean) -> Unit,
    val onLyricsUrl: (String) -> Unit,
    val onCanvasFullscreen: (Boolean) -> Unit,
    val onCanvasYOffset: (Float) -> Unit,
    val onAmbientMode: (app.spotwall.AmbientMode) -> Unit,
    val onAmbientBlur: (Float) -> Unit,
    val onCanvasLyricsShadow: (Boolean) -> Unit,
    val onArtUncropped: (Boolean) -> Unit,
    val onGlow: (Boolean) -> Unit,
    val onAccent: (Boolean) -> Unit,
    val onAwake: (Boolean) -> Unit,
    val onAutoHide: (Boolean) -> Unit,
    val onShadows: (Boolean) -> Unit,
    val onForceDark: (Boolean) -> Unit,
    val onAppFont: (String) -> Unit,
    val onLyricsFont: (String) -> Unit,
    val onScale: (Float) -> Unit,
    val onVolume: (Int) -> Unit,
    val onOpenSpotify: () -> Unit,
    val onPasteClipboard: () -> Boolean,
    val onSignOut: () -> Unit,
    val onPasteSession: (String) -> Boolean,
    val onShowIntro: () -> Unit,
    val onLogout: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onClose: () -> Unit,
)

/**
 * Quick settings, opened with a long press anywhere. A floating glass panel on the right in landscape,
 * a bottom sheet in portrait.
 */
@Composable
fun SettingsSheet(
    visible: Boolean,
    landscape: Boolean,
    settings: SettingsState,
    canvasStatus: String,
    statusColor: Color,
    volume: Int?,
    hasSession: Boolean,
    appFontMessage: String,
    lyricsFontMessage: String,
    accent: Color,
    actions: SheetActions,
) {
    // The cover's accent can be dark on light covers; on dark glass it must always read as a bright color.
    val tint = if (accent.luminance() < 0.45f) lerp(accent, Color.White, 0.55f) else accent

    AnimatedVisibility(visible, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.50f))
                .pointerInput(Unit) { detectTapGestures { actions.onClose() } },
        )
    }
    AnimatedVisibility(
        visible,
        enter = if (landscape) slideInHorizontally(tween(320)) { it } + fadeIn(tween(200))
        else slideInVertically(tween(320)) { it } + fadeIn(tween(200)),
        exit = if (landscape) slideOutHorizontally(tween(220)) { it } + fadeOut(tween(160))
        else slideOutVertically(tween(220)) { it } + fadeOut(tween(160)),
    ) {
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().padding(if (landscape) 12.dp else 0.dp),
            contentAlignment = if (landscape) Alignment.CenterEnd else Alignment.BottomCenter,
        ) {
            val shape = if (landscape) RoundedCornerShape(28.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                (if (landscape) Modifier.fillMaxHeight().width(400.dp) else Modifier.fillMaxWidth().fillMaxHeight(0.9f))
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(Color(0xF5202228), Color(0xF5121418))))
                    .background(Brush.radialGradient(listOf(tint.copy(alpha = 0.16f), Color.Transparent), center = Offset(0f, 0f), radius = 900f))
                    .border(1.dp, Line, shape)
                    // Swallow taps so only the scrim dismisses.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = if (landscape) 18.dp else 10.dp, bottom = 24.dp),
            ) {
                if (!landscape) {
                    Box(
                        Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp)
                            .size(width = 40.dp, height = 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)),
                    )
                }
                Header("Quick settings", actions.onClose)
                Spacer(Modifier.height(10.dp))
                Card { MoreRow("All settings", "Canvas source, fonts, display, lyrics sources and more", actions.onOpenSettings) }

                Group("Canvas")
                Card {
                    SwitchRow("Canvas video", "Looping artist video behind the player", settings.canvasEnabled, tint, actions.onCanvas)
                    Divider()
                    SwitchRow(
                        "Uncropped album art",
                        "The whole cover as a clean card. Turns the Canvas video off while on",
                        settings.artUncropped, tint, actions.onArtUncropped,
                    )
                    Divider()
                    StatusLine(canvasStatus, statusColor)
                }

                Group("Lyrics")
                Card {
                    SwitchRow("Glow on current line", "A soft halo around the line being sung", settings.glow, tint, actions.onGlow)
                    Divider()
                    SwitchRow("Accent from album art", "Tint the glow and background with the cover's color", settings.accentTint, tint, actions.onAccent)
                    Divider()
                    SliderRow(
                        "Text size", "${(settings.lyricsScale * 100).toInt()}%",
                        ((settings.lyricsScale - SettingsState.SCALE_MIN) / (SettingsState.SCALE_MAX - SettingsState.SCALE_MIN)).coerceIn(0f, 1f),
                        tint,
                    ) { actions.onScale(SettingsState.SCALE_MIN + it * (SettingsState.SCALE_MAX - SettingsState.SCALE_MIN)) }
                }

                Group("Playback")
                Card {
                    if (volume != null) {
                        SliderRow("Spotify volume", "$volume%", volume / 100f, tint) { actions.onVolume((it * 100).toInt()) }
                    } else {
                        Hint("Volume can't be changed remotely on this device.")
                    }
                }

                Spacer(Modifier.height(14.dp))
                Hint("Long-press anywhere to open this. Keys: Space play, L lyrics, Q queue, F fullscreen, V canvas, S settings.")
            }
        }
    }
}

/**
 * The full settings page: everything, in sections, on its own screen. The long-press sheet keeps only what people
 * change on the fly and links here. A centred column keeps it readable on a tablet.
 */
@Composable
fun SettingsScreen(
    visible: Boolean,
    settings: SettingsState,
    canvasStatus: String,
    statusColor: Color,
    volume: Int?,
    hasSession: Boolean,
    appFontMessage: String,
    lyricsFontMessage: String,
    accent: Color,
    actions: SheetActions,
    onBack: () -> Unit,
) {
    val tint = if (accent.luminance() < 0.45f) lerp(accent, Color.White, 0.55f) else accent
    AnimatedVisibility(
        visible,
        enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 14 },
        exit = fadeOut(tween(160)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF212329), Color(0xFF0E1013))))
                .background(Brush.radialGradient(listOf(tint.copy(alpha = 0.14f), Color.Transparent), center = Offset(0f, 0f), radius = 1100f))
                // Swallow touches so nothing underneath reacts, and long-press cannot reopen the sheet.
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                PageBar("Settings", "Changes apply instantly", onBack)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 32.dp),
                    ) {
                        Group("Canvas")
                        Card {
                            SwitchRow("Canvas video", "Looping artist video behind the player", settings.canvasEnabled, tint, actions.onCanvas)
                            Divider()
                            StatusLine(canvasStatus, statusColor)
                            Divider()
                            CanvasSourcePicker(
                                useService = settings.canvasUseService,
                                hasSession = hasSession,
                                canvasUrl = settings.canvasUrl,
                                accent = tint,
                                actions = actions,
                            )
                        }

                        // These two only change the landscape layout, and say so, but stay visible in portrait so they can be found.
                        run {
                            Group("Advanced Canvas")
                            Card {
                                SwitchRow(
                                    "Full-screen canvas",
                                    "Landscape: spread the Canvas video over the whole screen, behind the lyrics",
                                    settings.canvasFullscreen, tint, actions.onCanvasFullscreen,
                                )
                                Divider()
                                SliderRow(
                                    "Background blur", "${settings.ambientBlur.toInt()}",
                                    ((settings.ambientBlur - SettingsState.AMBIENT_BLUR_MIN) /
                                        (SettingsState.AMBIENT_BLUR_MAX - SettingsState.AMBIENT_BLUR_MIN)).coerceIn(0f, 1f),
                                    tint,
                                ) { actions.onAmbientBlur(SettingsState.AMBIENT_BLUR_MIN + it * (SettingsState.AMBIENT_BLUR_MAX - SettingsState.AMBIENT_BLUR_MIN)) }
                                Divider()
                                AmbientModeRow(settings.ambientMode, actions.onAmbientMode)
                                AnimatedVisibility(
                                    settings.canvasFullscreen,
                                    enter = expandVertically(tween(220)) + fadeIn(),
                                    exit = shrinkVertically(tween(180)) + fadeOut(),
                                ) {
                                    Column {
                                        Divider()
                                        SwitchRow(
                                            "Lyrics veil",
                                            "A soft dark gradient behind the lyrics so they stay readable over the video",
                                            settings.canvasLyricsShadow, tint, actions.onCanvasLyricsShadow,
                                        )
                                        Divider()
                                        YOffsetRow(settings.canvasYOffset, tint, actions.onCanvasYOffset)
                                    }
                                }
                            }
                        }

                        Group("Advanced lyrics")
                        Card {
                            SwitchRow(
                                "Spotify lyrics",
                                "Use Spotify's own synced lyrics first. LRCLIB stays as the fallback when Spotify has none",
                                settings.spotifyLyrics, tint, actions.onSpotifyLyrics,
                            )
                            AnimatedVisibility(
                                settings.spotifyLyrics,
                                enter = expandVertically(tween(220)) + fadeIn(),
                                exit = shrinkVertically(tween(180)) + fadeOut(),
                            ) {
                                Column {
                                    Divider()
                                    LyricsSourceBlock(settings.lyricsUseService, hasSession, settings.lyricsUrl, actions)
                                }
                            }
                        }

                        Group("Lyrics")
                        Card {
                            SwitchRow("Glow on current line", "A soft halo around the line being sung", settings.glow, tint, actions.onGlow)
                            Divider()
                            SwitchRow("Accent from album art", "Tint the glow and background with the cover's color", settings.accentTint, tint, actions.onAccent)
                            Divider()
                            SliderRow(
                                "Text size", "${(settings.lyricsScale * 100).toInt()}%",
                                ((settings.lyricsScale - SettingsState.SCALE_MIN) / (SettingsState.SCALE_MAX - SettingsState.SCALE_MIN)).coerceIn(0f, 1f),
                                tint,
                            ) { actions.onScale(SettingsState.SCALE_MIN + it * (SettingsState.SCALE_MAX - SettingsState.SCALE_MIN)) }
                        }

                        Group("Fonts")
                        Card {
                            Hint("Open fonts.google.com, pick a font, then paste the page link (or just the font's name). It is downloaded once and kept on this device.")
                            Divider()
                            FontField("App font", settings.appFont, appFontMessage, tint, actions.onAppFont)
                            Divider()
                            FontField("Lyrics font", settings.lyricsFont, lyricsFontMessage, tint, actions.onLyricsFont)
                        }

                        Group("Playback")
                        Card {
                            if (volume != null) {
                                SliderRow("Spotify volume", "$volume%", volume / 100f, tint) { actions.onVolume((it * 100).toInt()) }
                            } else {
                                Hint("Volume can't be changed remotely on this device.")
                            }
                        }

                        Group("Display")
                        Card {
                            SwitchRow("Always dark theme", "Keep light covers dark, with a deeper accent picked from the cover's darker colours", settings.forceDark, tint, actions.onForceDark)
                            Divider()
                            SwitchRow("Hide controls when idle", "Fade to title, artist and the seek bar; touch to bring them back", settings.autoHide, tint, actions.onAutoHide)
                            Divider()
                            SwitchRow("Shadows behind controls", "A faint halo that keeps text and icons readable on any picture", settings.shadows, tint, actions.onShadows)
                            Divider()
                            SwitchRow("Keep screen on", "For a desk or wall display", settings.keepAwake, tint, actions.onAwake)
                            Divider()
                            SwitchRow(
                                "Uncropped album art",
                                "Show the whole cover as a clean card, like any music player. Turns the Canvas video off while on",
                                settings.artUncropped, tint, actions.onArtUncropped,
                            )
                        }

                        Group("About")
                        Card {
                            AboutRows(actions.onShowIntro)
                        }

                        Spacer(Modifier.height(20.dp))
                        Button("Log out of Spotify", primary = false, danger = true, modifier = Modifier.fillMaxWidth(), onClick = actions.onLogout)
                        Spacer(Modifier.height(14.dp))
                        Hint("Long-press anywhere for quick settings. Keys: Space play, L lyrics, Q queue, F fullscreen, V canvas, S settings.")
                    }
                }
            }
        }
    }
}

/** Top bar of the full settings page: a back button, the title and a one-line note. */
@Composable
private fun PageBar(title: String, subtitle: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .clickableNoRipple(onBack)
                .semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) {
            BasicText("\u2039", style = TextStyle(Text0, 28.sp, FontWeight.Medium))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            BasicText(title, style = TextStyle(Text0, 26.sp, FontWeight.Bold, letterSpacing = (-0.5).sp))
            BasicText(subtitle, style = TextStyle(Text2, 12.sp))
        }
    }
}

/** A tappable row with a chevron, used to open the full settings page. */
@Composable
private fun MoreRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickableNoRipple(onClick).padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(title, style = TextStyle(Text0, 15.sp, FontWeight.Medium))
            BasicText(subtitle, style = TextStyle(Text2, 12.sp, lineHeight = 17.sp))
        }
        BasicText("\u203A", style = TextStyle(Text2, 22.sp))
    }
}

@Composable
private fun Header(title: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(title, style = TextStyle(Text0, 26.sp, FontWeight.Bold, letterSpacing = (-0.5).sp))
            BasicText("Changes apply instantly", style = TextStyle(Text2, 12.sp))
        }
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .clickableNoRipple(onClose)
                .semantics { contentDescription = "Close settings" },
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(Glyph.Close, 18.dp, { Text0 }, shadow = false)
        }
    }
}

@Composable
private fun Group(title: String) {
    BasicText(
        title.uppercase(),
        Modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp),
        style = TextStyle(Text2, 11.sp, FontWeight.SemiBold, letterSpacing = 1.3.sp),
    )
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardFill)
            .border(1.dp, Line, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) { content() }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
}

@Composable
private fun Hint(text: String) {
    BasicText(text, Modifier.padding(vertical = 10.dp, horizontal = 2.dp), style = TextStyle(Text2, 12.sp, lineHeight = 17.sp))
}

@Composable
private fun StatusLine(text: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 5.dp).size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        BasicText(text, style = TextStyle(Text1, 12.sp, lineHeight = 17.sp))
    }
}

/** iOS-style switch: the track takes the accent, the thumb glides. */
@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, accent: Color, onChange: (Boolean) -> Unit) {
    val thumbX by animateDpAsState(if (checked) 20.dp else 0.dp, spring(dampingRatio = 0.7f, stiffness = 700f), label = "thumb")
    val track by animateColorAsState(if (checked) accent else Color.White.copy(alpha = 0.18f), tween(200), label = "track")
    Row(
        Modifier
            .fillMaxWidth()
            .clickableNoRipple { onChange(!checked) }
            .semantics { contentDescription = "$title, ${if (checked) "on" else "off"}" }
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(title, style = TextStyle(Text0, 15.sp, FontWeight.Medium))
            Spacer(Modifier.height(2.dp))
            BasicText(subtitle, style = TextStyle(Text2, 12.sp, lineHeight = 16.sp))
        }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(width = 48.dp, height = 28.dp).clip(CircleShape).background(track).padding(2.dp)) {
            Box(Modifier.offset(x = thumbX).size(24.dp).clip(CircleShape).background(if (checked) Color(0xFF111317) else Color.White))
        }
    }
}

@Composable
private fun SliderRow(title: String, value: String, fraction: Float, accent: Color, onChange: (Float) -> Unit) {
    // Local copy while dragging so polling or recomposition can't fight the finger.
    var dragging by remember { mutableFloatStateOf(-1f) }
    val shown = if (dragging >= 0f) dragging else fraction
    val grow by animateFloatAsState(if (dragging >= 0f) 1f else 0f, spring(stiffness = 600f), label = "thumbGrow")
    Column(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(title, Modifier.weight(1f), style = TextStyle(Text0, 15.sp, FontWeight.Medium))
            BasicText(
                value,
                Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.09f)).padding(horizontal = 10.dp, vertical = 3.dp),
                style = TextStyle(Text1, 12.sp, FontWeight.Medium),
            )
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .semantics { contentDescription = title }
                .pointerInput(Unit) { detectTapGestures { o -> onChange((o.x / size.width).coerceIn(0f, 1f)) } }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { dragging = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { dragging = -1f },
                        onDragCancel = { dragging = -1f },
                    ) { change, _ ->
                        val f = (change.position.x / size.width).coerceIn(0f, 1f)
                        dragging = f
                        onChange(f)
                    }
                },
        ) {
            val h = 6.dp.toPx()
            val top = (size.height - h) / 2f
            val r = CornerRadius(h / 2f)
            val thumb = (9f + 2f * grow).dp.toPx()
            val x = (size.width * shown).coerceIn(thumb, size.width - thumb)
            drawRoundRect(Color.White.copy(alpha = 0.14f), Offset(0f, top), Size(size.width, h), r)
            drawRoundRect(accent, Offset(0f, top), Size(x, h), r)
            drawCircle(Color.Black.copy(alpha = 0.25f), thumb + 1.5.dp.toPx(), Offset(x, size.height / 2f + 1.dp.toPx()))
            drawCircle(Color.White, thumb, Offset(x, size.height / 2f))
        }
    }
}

@Composable
private fun Button(
    text: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    accent: Color = Color.White,
    onClick: () -> Unit,
) {
    val bg = when {
        primary -> accent
        danger -> Danger.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.10f)
    }
    val fg = when {
        primary -> Color(0xFF111317)
        danger -> Danger
        else -> Text0
    }
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(if (danger) Modifier.border(1.dp, Danger.copy(alpha = 0.25f), RoundedCornerShape(14.dp)) else Modifier)
            .clickableNoRipple(onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = TextStyle(fg, 14.sp, FontWeight.SemiBold))
    }
}

/**
 * Vertical position of the full-screen Canvas: − and + step buttons (5% per tap) around a label that shows the
 * current position. Tapping the label recentres it.
 */
@Composable
private fun YOffsetRow(offset: Float, accent: Color, onChange: (Float) -> Unit) {
    val step = 0.05f
    val label = when {
        offset < -0.02f -> "↑ ${(-offset * 100).toInt()}% up"
        offset > 0.02f  -> "↓ ${(offset  * 100).toInt()}% down"
        else            -> "Centered"
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText("Vertical position", style = TextStyle(Text0, 15.sp, FontWeight.Medium))
            Spacer(Modifier.height(1.dp))
            BasicText("Which part of the video stays in view when it is cropped", style = TextStyle(Text2, 12.sp))
        }
        Spacer(Modifier.width(8.dp))
        // − button
        StepButton("−", accent) { onChange((offset - step).coerceIn(-1f, 1f)) }
        Spacer(Modifier.width(6.dp))
        // Label (tap to reset)
        Box(
            Modifier
                .widthIn(min = 72.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .clickableNoRipple { onChange(0f) }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(label, style = TextStyle(Text1, 12.sp, FontWeight.SemiBold))
        }
        Spacer(Modifier.width(6.dp))
        // + button
        StepButton("+", accent) { onChange((offset + step).coerceIn(-1f, 1f)) }
    }
}

/** Small square icon-style button for step controls. */
@Composable
private fun StepButton(label: String, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.18f))
            .clickableNoRipple(onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = TextStyle(accent, 20.sp, FontWeight.Bold))
    }
}

/**
 * Chooses which Canvas source is used: a Spotify session (sp_dc cookie) or a service URL you host. Both stay saved
 * while you switch, so tapping a tab never deletes anything; "Remove session" is the only thing that signs out.
 */
@Composable
private fun SourceTabs(useService: Boolean, onPick: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        @Composable
        fun Tab(label: String, selected: Boolean, onClick: () -> Unit) {
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                    .clickableNoRipple(onClick)
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(label, style = TextStyle(if (selected) Text0 else Text2, 13.sp, FontWeight.SemiBold))
            }
        }
        Tab("Spotify Session", selected = !useService) { onPick(false) }
        Tab("Service URL", selected = useService) { onPick(true) }
    }
}

@Composable
private fun CanvasSourcePicker(
    useService: Boolean,
    hasSession: Boolean,
    canvasUrl: String,
    accent: Color,
    actions: SheetActions,
) {
    val tab = useService
    Column(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
        BasicText("Canvas source", style = TextStyle(Text0, 15.sp, FontWeight.Medium))
        Spacer(Modifier.height(4.dp))
        BasicText(
            "Pick one: a Spotify session (fetched directly) or a URL you host. Switching keeps both saved.",
            style = TextStyle(Text2, 12.sp, lineHeight = 17.sp),
        )
        Spacer(Modifier.height(12.dp))

        SourceTabs(tab) { actions.onCanvasSource(it) }

        Spacer(Modifier.height(14.dp))

        AnimatedContent(tab, label = "canvasSource") { useUrl: Boolean ->
            if (!useUrl) {
                // ── Spotify session block ─────────────────────────────────────────
                var manual by remember { mutableStateOf(false) }
                var text by remember { mutableStateOf("") }
                var bad by remember { mutableStateOf(false) }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText("sp_dc session cookie", Modifier.weight(1f), style = TextStyle(Text1, 13.sp))
                        if (hasSession) {
                            BasicText(
                                "Saved",
                                Modifier.clip(CircleShape).background(Color(0xFF4ADE80).copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 3.dp),
                                style = TextStyle(Color(0xFF4ADE80), 12.sp, FontWeight.SemiBold),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    BasicText(
                        if (hasSession) "Stored encrypted on this device. Canvas is fetched straight from Spotify."
                        else "Log in at open.spotify.com, copy the sp_dc cookie (DevTools → Application → Cookies), paste below. Unofficial.",
                        style = TextStyle(Text2, 12.sp, lineHeight = 17.sp),
                    )
                    if (bad) BasicText("Clipboard doesn't contain an sp_dc value.", Modifier.padding(top = 6.dp), style = TextStyle(Danger, 12.sp))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasSession) {
                            Button("Remove session", primary = false, onClick = actions.onSignOut)
                        } else {
                            Button("Open Spotify", primary = false, onClick = actions.onOpenSpotify)
                            Button("Paste", primary = true, accent = accent, onClick = { bad = !actions.onPasteClipboard() })
                        }
                        Button(if (manual) "Hide" else "Type", primary = false, onClick = { manual = !manual })
                    }
                    AnimatedVisibility(manual, enter = expandVertically(tween(220)) + fadeIn(), exit = shrinkVertically(tween(180)) + fadeOut()) {
                        Column(Modifier.padding(top = 12.dp)) {
                            InputField(text, "sp_dc value", KeyboardType.Password, isError = bad) { text = it; bad = false }
                            Spacer(Modifier.height(8.dp))
                            Button("Save", primary = true, accent = accent, onClick = {
                                if (actions.onPasteSession(text)) { text = ""; manual = false } else bad = true
                            })
                        }
                    }
                }
            } else {
                // ── Service URL block ─────────────────────────────────────────────
                var text by remember(canvasUrl) { mutableStateOf(canvasUrl) }
                val valid = text.isBlank() || app.spotwall.cleanCanvasUrl(text) != null
                Column {
                    BasicText(
                        "HTTPS base URL of a Canvas service you host (see CANVAS.md).",
                        style = TextStyle(Text2, 12.sp, lineHeight = 17.sp),
                    )
                    Spacer(Modifier.height(10.dp))
                    InputField(text, "https://your-canvas-service.example.com", KeyboardType.Uri, isError = !valid) {
                        text = it
                        if (it.isBlank() || app.spotwall.cleanCanvasUrl(it) != null) actions.onCanvasUrl(it)
                    }
                    if (!valid) {
                        BasicText("Must start with https://", Modifier.padding(top = 6.dp), style = TextStyle(Danger, 12.sp))
                    } else if (text.isNotBlank()) {
                        BasicText(
                            "Canvas fetched from your service, not from Spotify.",
                            Modifier.padding(top = 6.dp),
                            style = TextStyle(Text2, 12.sp),
                        )
                    }
                }
            }
        }
    }
}

/** Picks how the Canvas background is blurred: GPU (smoothest), CPU (lightest) or a hybrid of the two. */
@Composable
private fun AmbientModeRow(mode: app.spotwall.AmbientMode, onPick: (app.spotwall.AmbientMode) -> Unit) {
    val modes = app.spotwall.AmbientMode.values()
    val labels = listOf("GPU", "CPU", "Hybrid")
    Column(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
        BasicText("Background blur method", style = TextStyle(Text0, 15.sp, FontWeight.Medium))
        Spacer(Modifier.height(4.dp))
        BasicText(
            when (mode) {
                app.spotwall.AmbientMode.Gpu -> "Blurred on the GPU every frame: the smoothest look, heaviest on a slower tablet."
                app.spotwall.AmbientMode.Cpu -> "Blurred once per frame on the CPU: the lightest, so the smoothest video, but it can show faint colour banding."
                app.spotwall.AmbientMode.Hybrid -> "CPU-prepared frames with a lighter GPU blur on top, to smooth out the banding."
            },
            style = TextStyle(Text2, 12.sp, lineHeight = 17.sp),
        )
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            modes.forEachIndexed { i, m ->
                val selected = m == mode
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                        .clickableNoRipple { onPick(m) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(labels[i], style = TextStyle(if (selected) Text0 else Text2, 13.sp, FontWeight.SemiBold))
                }
            }
        }
    }
}

/** Where Spotify's lyrics come from: the saved Spotify session (shared with Canvas) or a service you host. */
@Composable
private fun LyricsSourceBlock(useService: Boolean, hasSession: Boolean, lyricsUrl: String, actions: SheetActions) {
    Column(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
        BasicText("Lyrics source", style = TextStyle(Text0, 15.sp, FontWeight.Medium))
        Spacer(Modifier.height(4.dp))
        BasicText(
            "Pick one: your Spotify session (the same one Canvas uses) or a URL you host. Unofficial, see LYRICS.md.",
            style = TextStyle(Text2, 12.sp, lineHeight = 17.sp),
        )
        Spacer(Modifier.height(12.dp))
        SourceTabs(useService) { actions.onLyricsSource(it) }
        Spacer(Modifier.height(14.dp))
        if (!useService) {
            BasicText(
                if (hasSession) "Using your saved Spotify session. Lyrics are fetched straight from Spotify."
                else "No session saved yet. In the Canvas card above, choose Spotify Session and add your sp_dc cookie; lyrics reuse it.",
                style = TextStyle(if (hasSession) Text1 else Text2, 12.sp, lineHeight = 17.sp),
            )
        } else {
            var text by remember(lyricsUrl) { mutableStateOf(lyricsUrl) }
            val valid = text.isBlank() || app.spotwall.cleanLyricsUrl(text) != null
            BasicText(
                "HTTPS base URL of a lyrics service you host (see LYRICS.md).",
                style = TextStyle(Text2, 12.sp, lineHeight = 17.sp),
            )
            Spacer(Modifier.height(10.dp))
            InputField(text, "https://your-lyrics-service.example.com", KeyboardType.Uri, isError = !valid) {
                text = it
                if (it.isBlank() || app.spotwall.cleanLyricsUrl(it) != null) actions.onLyricsUrl(it)
            }
            if (!valid) {
                BasicText("Must start with https://", Modifier.padding(top = 6.dp), style = TextStyle(Danger, 12.sp))
            } else if (text.isNotBlank()) {
                BasicText("Lyrics fetched from your service, not from Spotify.", Modifier.padding(top = 6.dp), style = TextStyle(Text2, 12.sp))
            }
        }
    }
}

@Composable
private fun InputField(
    value: String,
    placeholder: String,
    keyboard: KeyboardType,
    isError: Boolean,
    onChange: (String) -> Unit,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(Text0, 14.sp, fontFamily = Fonts.app),
        cursorBrush = SolidColor(Text0),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .border(1.dp, if (isError) Danger.copy(alpha = 0.7f) else Line, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 13.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) BasicText(placeholder, style = TextStyle(Text2, 14.sp))
            inner()
        },
    )
}

/** One Google Fonts field: paste a link or name, Apply downloads it, Reset returns to the system font. */
@Composable
private fun FontField(title: String, current: String, message: String, accent: Color, onApply: (String) -> Unit) {
    var text by remember(current) { mutableStateOf(current) }
    val failed = message.startsWith("Couldn't") || message.startsWith("That doesn't")
    Column(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(title, Modifier.weight(1f), style = TextStyle(Text0, 15.sp, FontWeight.Medium))
            BasicText(
                current.ifEmpty { "System" },
                Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.09f)).padding(horizontal = 10.dp, vertical = 3.dp),
                style = TextStyle(Text1, 12.sp, FontWeight.Medium),
            )
        }
        Spacer(Modifier.height(10.dp))
        InputField(text, "Google Fonts link or name, e.g. Poppins", KeyboardType.Uri, isError = failed) { text = it }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button("Apply", primary = true, accent = accent, onClick = { onApply(text) })
            if (current.isNotEmpty() || text.isNotBlank()) {
                Button("Reset", primary = false, onClick = { text = ""; onApply("") })
            }
        }
        if (message.isNotEmpty()) {
            BasicText(
                message,
                Modifier.padding(top = 8.dp),
                style = TextStyle(if (failed) Danger else Text1, 12.sp, lineHeight = 17.sp),
            )
        }
    }
}

/** Links to the project, plus a way to replay the first-run walkthrough. */
@Composable
private fun AboutRows(onShowIntro: () -> Unit) {
    val uri = LocalUriHandler.current
    @Composable
    fun Row(title: String, subtitle: String, onClick: () -> Unit) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().clickableNoRipple(onClick).padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(title, style = TextStyle(Text0, 15.sp, FontWeight.Medium))
                BasicText(subtitle, style = TextStyle(Text2, 12.sp))
            }
            BasicText("\u203A", style = TextStyle(Text2, 22.sp))
        }
    }
    Row("Show the intro again", "A quick tour of what Spotwall does", onShowIntro)
    Divider()
    Row("Source code on GitHub", "Report issues, read the code, contribute") { uri.openUri(app.spotwall.Links.GITHUB) }
    Divider()
    Row("Canvas guide", "How to turn on Canvas videos, plus a ready-made service") { uri.openUri(app.spotwall.Links.CANVAS_GUIDE) }
    Divider()
    Row("Alternate lyrics guide", "Spotify's own synced lyrics, plus a ready-made service") { uri.openUri(app.spotwall.Links.LYRICS_GUIDE) }
    Divider()
    Row("Credits", "The projects that made this possible") { uri.openUri(app.spotwall.Links.CREDITS) }
    Hint("Spotwall ${app.spotwall.BuildConfig.VERSION_NAME}. Independent; not affiliated with Spotify.")
}
