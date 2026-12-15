package com.flowbench.companion.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.flowbench.companion.data.ThemeMode

private val FlowBenchLightScheme = lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF00677D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB5EBFF),
    onSecondaryContainer = Color(0xFF001F27),
    tertiary = Color(0xFF5B5FC7),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE3E0FF),
    onTertiaryContainer = Color(0xFF171856),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF8F9FC),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFE1E5EE),
    onSurfaceVariant = Color(0xFF44474F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F5FA),
    surfaceContainer = Color(0xFFECEFF6),
    surfaceContainerHigh = Color(0xFFE6EAF2),
    surfaceContainerHighest = Color(0xFFE0E4EC),
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFC4C6D0),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val FlowBenchDarkScheme = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF7BD3EE),
    onSecondary = Color(0xFF003642),
    secondaryContainer = Color(0xFF004E5F),
    onSecondaryContainer = Color(0xFFB5EBFF),
    tertiary = Color(0xFFC2C1FF),
    onTertiary = Color(0xFF2B2E82),
    tertiaryContainer = Color(0xFF42459C),
    onTertiaryContainer = Color(0xFFE3E0FF),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44474F),
    onSurfaceVariant = Color(0xFFC4C6D0),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C22),
    surfaceContainer = Color(0xFF1E2128),
    surfaceContainerHigh = Color(0xFF282B33),
    surfaceContainerHighest = Color(0xFF33363E),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

data class SemanticColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val chartCpu: Color,
    val chartMemory: Color,
    val chartDown: Color,
    val chartUp: Color,
)

private val LightSemanticColors = SemanticColors(
    success = Color(0xFF137333),
    successContainer = Color(0xFFE6F4EA),
    onSuccessContainer = Color(0xFF0D5224),
    warning = Color(0xFFB06000),
    warningContainer = Color(0xFFFEF7E0),
    onWarningContainer = Color(0xFF7A4100),
    danger = Color(0xFFC5221F),
    dangerContainer = Color(0xFFFCE8E6),
    onDangerContainer = Color(0xFF8C1815),
    chartCpu = Color(0xFF0B57D0),
    chartMemory = Color(0xFF7B5EA7),
    chartDown = Color(0xFF007B83),
    chartUp = Color(0xFF137333),
)

private val DarkSemanticColors = SemanticColors(
    success = Color(0xFF81C995),
    successContainer = Color(0xFF14351F),
    onSuccessContainer = Color(0xFFA8E6BA),
    warning = Color(0xFFFDD663),
    warningContainer = Color(0xFF3D2D0A),
    onWarningContainer = Color(0xFFFFE699),
    danger = Color(0xFFF28B82),
    dangerContainer = Color(0xFF461918),
    onDangerContainer = Color(0xFFFFB4AB),
    chartCpu = Color(0xFF8AB4F8),
    chartMemory = Color(0xFFC58AF9),
    chartDown = Color(0xFF78D9EC),
    chartUp = Color(0xFF81C995),
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }
val LocalIsDarkTheme = staticCompositionLocalOf { false }

private val FlowBenchTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun FlowBenchTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FlowBenchDarkScheme
        else -> FlowBenchLightScheme
    }
    val semantic = if (darkTheme) DarkSemanticColors else LightSemanticColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalSemanticColors provides semantic,
        LocalIsDarkTheme provides darkTheme,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FlowBenchTypography,
            content = content,
        )
    }
}
