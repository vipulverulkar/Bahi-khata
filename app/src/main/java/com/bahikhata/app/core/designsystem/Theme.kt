package com.bahikhata.app.core.designsystem

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BahiGreen = Color(0xFF166534)
val BahiEmerald = Color(0xFF16A34A)
val BahiWarning = Color(0xFFF59E0B)
val BahiError = Color(0xFFDC2626)
val BahiBackground = Color(0xFFF8FAFC)
val BahiSurface = Color(0xFFFFFFFF)
val BahiTextPrimary = Color(0xFF1E293B)
val BahiTextSecondary = Color(0xFF64748B)

private val LightColors = lightColorScheme(
    primary = BahiGreen,
    onPrimary = Color.White,
    secondary = BahiEmerald,
    onSecondary = Color.White,
    tertiary = BahiWarning,
    error = BahiError,
    background = BahiBackground,
    onBackground = BahiTextPrimary,
    surface = BahiSurface,
    onSurface = BahiTextPrimary,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = BahiTextSecondary
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4ADE80),
    onPrimary = Color(0xFF052E16),
    secondary = Color(0xFF22C55E),
    onSecondary = Color(0xFF052E16),
    tertiary = BahiWarning,
    error = Color(0xFFF87171),
    background = Color(0xFF0F172A),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF1E293B),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF334155),
    onSurfaceVariant = Color(0xFF94A3B8)
)

enum class AppTheme {
    SYSTEM, LIGHT, DARK;

    fun isDark(context: Context): Boolean = when (this) {
        LIGHT -> false
        DARK -> true
        SYSTEM -> {
            val mode = context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK
            mode == Configuration.UI_MODE_NIGHT_YES
        }
    }

    companion object {
        fun fromName(name: String): AppTheme =
            values().firstOrNull { it.name == name } ?: SYSTEM
    }
}

@Composable
fun BahiKhataTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content
    )
}
