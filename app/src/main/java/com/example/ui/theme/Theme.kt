package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TinyVoxelColorScheme =
  darkColorScheme(
    primary = VoxelEmerald,
    onPrimary = Color(0xFF07210B),
    secondary = VoxelAmber,
    onSecondary = Color(0xFF281700),
    tertiary = VoxelTerracotta,
    background = Color(0xFF0E1412),
    surface = VoxelHudSurface,
    onBackground = VoxelTextPrimary,
    onSurface = VoxelTextPrimary,
  )

@Composable
fun TinyVoxelTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = TinyVoxelColorScheme,
    typography = Typography,
    content = content,
  )
}
