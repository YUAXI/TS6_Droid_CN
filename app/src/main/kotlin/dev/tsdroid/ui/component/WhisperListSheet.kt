package dev.tsdroid.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tsdroid.han.R
import dev.tsdroid.service.WhisperRouting
import dev.tsdroid.service.WhisperTargets
import dev.tslib.Channel
import dev.tslib.ServerGroup

/**
 * 密聊 list editor, the same idea as the desktop client's whisper list: pick the
 * clients, channels and server groups that should hear you, and see at a glance
 * what is currently selected.
 *
 * A group row shows how many members are online for orientation only — a group
 * is routed by the server as one target, so its size does not count against the
 * server's whisper-client limit.
 */
@Composable
fun WhisperListSheet(
    targets: WhisperTargets,
    groups: List<ServerGroup>,
    channels: List<Channel>,
    members: List<Pair<String, String>>,
    membersOfGroup: (Long) -> Int,
    onApply: (WhisperTargets) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(targets) { mutableStateOf(targets) }
    var section by remember { mutableStateOf(0) }
    val sections = listOf(R.string.whisper_section_members, R.string.whisper_section_channels, R.string.whisper_section_groups)
    GlassBottomSheet(onDismissRequest = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.whisper_edit), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(enabled = draft.isNotEmpty, onClick = { draft = WhisperTargets() }) {
                Text(stringResource(R.string.whisper_clear_list))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            sections.forEachIndexed { i, label ->
                FilterChip(
                    selected = i == section,
                    onClick = { section = i },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 355.dp)) {
            when (section) {
                0 -> {
                    if (members.isEmpty()) item { Text(stringResource(R.string.whisper_no_members)) }
                    items(members, key = { "member_${it.first}" }) { (key, nickname) ->
                        CheckRow(
                            checked = draft.hasClient(key), title = nickname, detail = null,
                            enabled = draft.hasClient(key) || draft.canAdd(),
                            onClick = { draft = draft.toggleClient(key) },
                        )
                    }
                }
                1 -> items(channels, key = { "channel_${it.id}" }) { channel ->
                    CheckRow(
                        checked = draft.hasChannel(channel.id), title = channel.name,
                        detail = stringResource(R.string.voice_only),
                        enabled = draft.hasChannel(channel.id) || draft.canAdd(),
                        onClick = { draft = draft.toggleChannel(channel.id) },
                    )
                }
                else -> {
                    if (groups.isEmpty()) item { Text(stringResource(R.string.whisper_groups_unavailable)) }
                    items(groups, key = { "group_${it.id}" }) { group ->
                        CheckRow(
                            checked = draft.hasGroup(group.id), title = group.name,
                            detail = stringResource(R.string.whisper_group_members, membersOfGroup(group.id)),
                            enabled = draft.hasGroup(group.id) || draft.canAdd(),
                            onClick = { draft = draft.toggleGroup(group.id) },
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.target_count, draft.size, WhisperRouting.MAX_TARGETS),
                Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            Button(onClick = { onApply(draft) }) { Text(stringResource(R.string.save)) }
        }
    }
}

@Composable
fun WhisperTextSheet(
    recipients: List<Pair<String, String>>,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    GlassBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.imePadding()) {
        Text(stringResource(R.string.whisper_text_title), style = MaterialTheme.typography.titleMedium)
        if (recipients.isEmpty()) {
            Text(stringResource(R.string.whisper_text_none), Modifier.padding(vertical = 12.dp))
        } else {
            LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 140.dp)) {
                items(recipients) { (_, name) -> Text(name, color = MaterialTheme.colorScheme.primary) }
            }
            Text(stringResource(R.string.whisper_text_note), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), maxLines = 3)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            Button(onClick = { onSend(text) }, enabled = text.isNotBlank() && recipients.isNotEmpty()) {
                Text(stringResource(R.string.send))
            }
        }
    }
}

@Composable
private fun CheckRow(
    checked: Boolean,
    title: String,
    detail: String?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onClick() }, enabled = enabled)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
