package dev.tsdroid.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import dev.tsdroid.ui.theme.LocalAppearance

@Composable
fun AppBackground() {
    if (LocalAppearance.current.gradient) {
        val colors = MaterialTheme.colorScheme
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(
            0f to colors.primaryContainer,
            .46f to colors.surface,
            1f to androidx.compose.ui.graphics.lerp(colors.surface, colors.primary, .09f),
        )))
    }
}
