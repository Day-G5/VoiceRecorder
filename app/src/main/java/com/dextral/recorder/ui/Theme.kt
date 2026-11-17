package com.dextral.recorder.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFFC62828), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6), onPrimaryContainer = Color(0xFF410002),
    secondaryContainer = Color(0xFFF2DEDC), onSecondaryContainer = Color(0xFF2C1513),
    background = Color(0xFFFFFBFA), surface = Color(0xFFFFFBFA),
    surfaceVariant = Color(0xFFF5DDDA), onSurfaceVariant = Color(0xFF534341),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFF8A80), onPrimary = Color(0xFF4A0008),
    primaryContainer = Color(0xFF7F1D1D), onPrimaryContainer = Color(0xFFFFDAD6),
    secondaryContainer = Color(0xFF5D3F3C), onSecondaryContainer = Color(0xFFF2DEDC),
    background = Color(0xFF181211), surface = Color(0xFF181211),
    surfaceVariant = Color(0xFF534341), onSurfaceVariant = Color(0xFFD8C2BF),
)

@Composable
fun RecorderTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
