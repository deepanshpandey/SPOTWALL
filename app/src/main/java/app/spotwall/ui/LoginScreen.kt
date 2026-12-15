package app.spotwall.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import app.spotwall.Links
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun LoginScreen(configured: Boolean, failed: Boolean, onLogin: () -> Unit, onTour: () -> Unit) {
    val uri = LocalUriHandler.current
    Column(
        Modifier.fillMaxSize().background(DefaultLook.bgDeep).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText("Spotwall", style = TextStyle(color = TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(8.dp))
        BasicText(
            "A full-screen Now Playing view with synced lyrics.",
            style = TextStyle(color = TextMuted, fontSize = 16.sp, textAlign = TextAlign.Center),
        )
        Spacer(Modifier.height(32.dp))
        if (configured) {
            BasicText(
                "Log in with Spotify",
                style = TextStyle(color = OnAccent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(DefaultLook.accent)
                    .clickableNoRipple(onLogin)
                    .padding(horizontal = 32.dp, vertical = 14.dp),
            )
        } else {
            BasicText(
                "Add SPOTIFY_CLIENT_ID to local.properties and rebuild. Register the redirect URI spotwall://callback in your Spotify app settings.",
                style = TextStyle(color = TextPrimary, fontSize = 15.sp, textAlign = TextAlign.Center),
                modifier = Modifier.widthIn(max = 420.dp),
            )
        }
        if (failed) {
            Spacer(Modifier.height(16.dp))
            BasicText("Login failed. Please try again.", style = TextStyle(color = TextMuted, fontSize = 14.sp))
        }
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Take the tour", Modifier.clickableNoRipple(onTour))
            Pill("GitHub", Modifier.clickableNoRipple { uri.openUri(Links.GITHUB) })
            Pill("Canvas guide", Modifier.clickableNoRipple { uri.openUri(Links.CANVAS_GUIDE) })
        }
    }
}
