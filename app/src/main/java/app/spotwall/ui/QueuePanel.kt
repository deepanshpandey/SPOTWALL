package app.spotwall.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.spotwall.spotify.QueueItem

private val QueueTitle get() = TextStyle(color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
private val QueueSub get() = TextStyle(color = TextMuted, fontSize = 13.sp)

@Composable
fun QueuePanel(
    items: List<QueueItem>,
    loadThumb: suspend (String) -> ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(TextPrimary.copy(alpha = 0.06f))) {
        if (items.isEmpty()) {
            BasicText(
                "Nothing queued",
                style = QueueSub,
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(10.dp)) {
                items(items, key = { it.id }) { item ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val thumb by produceState<ImageBitmap?>(null, item.coverUrl) {
                            value = item.coverUrl?.let { loadThumb(it) }
                        }
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(TextPrimary.copy(alpha = 0.08f))) {
                            thumb?.let {
                                Image(it, null, Modifier.size(48.dp), contentScale = ContentScale.Crop)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            BasicText(item.title, style = QueueTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            BasicText(item.artists, style = QueueSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
