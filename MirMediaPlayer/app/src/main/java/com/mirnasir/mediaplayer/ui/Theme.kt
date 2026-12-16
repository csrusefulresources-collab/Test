package com.mirnasir.mediaplayer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF0D1333)
val Indigo = Color(0xFF1A237E)
val DialogBg = Color(0xFF1B2158)

@Composable
fun MirPlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF90CAF9),
            onPrimary = Color.Black,
            background = Bg,
            onBackground = Color.White,
            surface = DialogBg,
            onSurface = Color.White
        ),
        content = content
    )
}
