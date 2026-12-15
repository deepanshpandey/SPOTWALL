package app.spotwall.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/**
 * Drop-in replacement for foundation's BasicText that applies the app font chosen in settings to every label
 * that does not name its own family (the lyrics do, so they can use a separate font).
 */
@Composable
fun BasicText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = TextStyle.Default,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
) {
    val family = Fonts.app
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = if (style.fontFamily == null && family != null) style.copy(fontFamily = family) else style,
        onTextLayout = onTextLayout ?: {},
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
    )
}
