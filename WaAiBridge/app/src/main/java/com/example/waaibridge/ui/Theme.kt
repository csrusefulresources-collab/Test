package com.example.waaibridge.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF4ADE80), onPrimary = Color(0xFF00210E), secondary = Color(0xFF25D366))
    } else {
        lightColorScheme(primary = Color(0xFF128C7E), onPrimary = Color.White, secondary = Color(0xFF25D366))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
