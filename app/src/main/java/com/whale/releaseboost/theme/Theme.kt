package com.whale.releaseboost.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.itos.coui.theme.LocalCouiDarkTheme

/** 主题模式：跟随系统 / 浅色 / 深色。动态取色在 Android 12+ 生效。 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

private val DeepBlue = Color(0xFF1A3A6B)
private val OceanBlue = Color(0xFF2E6BB8)

private val LightColors = lightColorScheme(
    primary = DeepBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E6FA),
    onPrimaryContainer = Color(0xFF0E2A52),
    secondary = OceanBlue,
    tertiary = Color(0xFF6B4FA8),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DC4FF),
    onPrimary = Color(0xFF0E2A52),
    primaryContainer = Color(0xFF24456F),
    onPrimaryContainer = Color(0xFFD8E6FA),
    secondary = Color(0xFF8FB8E8),
    tertiary = Color(0xFFC4A9F0),
)

@Composable
fun GhReleaseBoostTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (dark) DarkColors else LightColors
    }
    MaterialTheme(colorScheme = colors) {
        // 让 COUI 凝光组件跟随 App 的深浅模式（而非仅系统设置）。
        CompositionLocalProvider(LocalCouiDarkTheme provides dark) {
            content()
        }
    }
}
