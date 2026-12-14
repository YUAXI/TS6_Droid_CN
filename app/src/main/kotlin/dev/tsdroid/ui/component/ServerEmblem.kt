package dev.tsdroid.ui.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.tsdroid.han.R
import dev.tsdroid.ui.theme.LocalAppearance

internal enum class Emblem(val label: Int, val icon: ImageVector, val top: Color, val bottom: Color) {
    ORBIT(R.string.emblem_orbit, Icons.Filled.RocketLaunch, Color(0xFFAB86FA), Color(0xFF423BAF)),
    ARCADE(R.string.emblem_arcade, Icons.Filled.SportsEsports, Color(0xFF51BDFB), Color(0xFF1151BA)),
    FOREST(R.string.emblem_forest, Icons.Filled.Forest, Color(0xFF3FCC94), Color(0xFF036C62)),
    CAMP(R.string.emblem_camp, Icons.Filled.LocalFireDepartment, Color(0xFFFFAC46), Color(0xFFC12E33)),
    PAWS(R.string.emblem_paws, Icons.Filled.Pets, Color(0xFFFF92B6), Color(0xFFA82E72)),
    SAIL(R.string.emblem_sail, Icons.Filled.Sailing, Color(0xFF3DCEDE), Color(0xFF175192));

    companion object {
        fun resolve(choice: String?, address: String): Emblem =
            entries.find { it.name == choice } ?: entries[Math.floorMod(address.hashCode(), entries.size)]
    }
}

@Composable
private fun BadgeArt(art: Emblem) {
    Box(Modifier.fillMaxSize().clip(CircleShape)
        .background(Brush.linearGradient(listOf(art.top, art.bottom)))
        .drawBehind {
            val d = size.minDimension
            drawCircle(Color.White.copy(alpha = .13f), d * .49f, Offset(d * .21f, d * .1f))
            drawCircle(Color.White.copy(alpha = .19f), d * .38f, Offset(d * .96f, d * .86f))
            drawCircle(Color.White.copy(alpha = .72f), d * .029f, Offset(d * .75f, d * .21f))
        }, contentAlignment = Alignment.Center) {
        Icon(art.icon, null, Modifier.fillMaxSize(.61f), tint = Color.White)
    }
}

@Composable
internal fun ServerEmblem(address: String, choice: String? = null, remote: ImageBitmap? = null,
    modifier: Modifier = Modifier.size(44.dp)) {
    val art = Emblem.resolve(choice, address)
    Crossfade(remote.takeIf { choice == null } to art, modifier = modifier,
        animationSpec = tween(if (LocalAppearance.current.reducedMotion) 0 else 180), label = "serverEmblem") { (bitmap, badge) ->
        if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Fit)
        else BadgeArt(badge)
    }
}

@Composable
internal fun ServerEmblemPicker(selected: String?, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.server_emblem)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Emblem.entries.chunked(3).forEach { group ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        group.forEach { art ->
                            val active = selected == art.name
                            val shape = RoundedCornerShape(18.dp)
                            Column(Modifier.weight(1f).clip(shape)
                                .selectable(active, role = Role.RadioButton) { onPick(art.name) }
                                .then(if (active) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                                .padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(50.dp)) { BadgeArt(art) }
                                Text(stringResource(art.label), Modifier.padding(top = 6.dp),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(null) }) { Text(stringResource(R.string.emblem_auto)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
