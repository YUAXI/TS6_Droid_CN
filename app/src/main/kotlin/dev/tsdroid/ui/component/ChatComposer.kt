package dev.tsdroid.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tsdroid.han.R
import dev.tsdroid.ui.icon.AppIcons

@Composable
internal fun QuoteStrip(text: String, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Row(modifier.background(color.copy(alpha = .09f), RoundedCornerShape(6.dp))
        .height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(color, CircleShape))
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 5.dp), maxLines = 2,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun ChatComposer(
    value: String, onChange: (String) -> Unit, enabled: Boolean, placeholder: String,
    quote: String?, onCancelQuote: () -> Unit, onAttach: (() -> Unit)?, onSend: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var emojis by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        Surface(Modifier.weight(1f), shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainer, contentColor = scheme.onSurface, shadowElevation = 1.dp) {
            Column {
                if (quote != null) {
                    Row(Modifier.padding(start = 14.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        QuoteStrip(quote, Modifier.weight(1f))
                        IconButton(onClick = onCancelQuote) {
                            Icon(AppIcons.Close, stringResource(R.string.cancel))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(onClick = { emojis = true }, enabled = enabled) {
                            Icon(Icons.Outlined.SentimentSatisfied, stringResource(R.string.chat_emoji))
                        }
                        DropdownMenu(expanded = emojis && enabled, onDismissRequest = { emojis = false }) {
                            listOf("😄", "😂", "👍", "👋", "🙌", "🥹", "😎", "🤔", "🎉", "❤️", "🔥", "🌙")
                                .chunked(4).forEach { group ->
                                    Row {
                                        group.forEach { emoji ->
                                            IconButton(onClick = { onChange(value + emoji); emojis = false }) {
                                                Text(emoji, fontSize = 21.sp)
                                            }
                                        }
                                    }
                                }
                        }
                    }
                    BasicTextField(value, onChange, Modifier.weight(1f).padding(vertical = 9.dp, horizontal = 2.dp),
                        enabled = enabled, maxLines = 4, cursorBrush = SolidColor(scheme.primary),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                        decorationBox = { field ->
                            Box {
                                if (value.isEmpty()) Text(placeholder, color = scheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                field()
                            }
                        })
                    if (onAttach != null) {
                        IconButton(onClick = onAttach, enabled = enabled) {
                            Icon(AppIcons.Attach, stringResource(R.string.attach_file))
                        }
                    } else Spacer(Modifier.width(12.dp))
                }
            }
        }
        FilledIconButton(onClick = onSend, enabled = enabled && value.isNotBlank(), modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.filledIconButtonColors(disabledContainerColor = scheme.primary.copy(alpha = .58f),
                disabledContentColor = scheme.onPrimary)) {
            Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send))
        }
    }
}
