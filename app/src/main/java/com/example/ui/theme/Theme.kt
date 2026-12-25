package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

data class SpendWiseSemanticColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val transfer: Color,
    val cardBorder: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val accentGlow: Color,
    val isDark: Boolean,
)

private val LightSemanticColors = SpendWiseSemanticColors(
    income = IncomeEmerald,
    incomeContainer = IncomeEmeraldContainer,
    expense = ExpenseCoral,
    expenseContainer = ExpenseCoralContainer,
    warning = WarningAmber,
    warningContainer = WarningAmberContainer,
    transfer = TransferSlate,
    cardBorder = LightBorder,
    heroStart = Color(0xFF182C2A),
    heroEnd = Color(0xFF284742),
    onHero = Color(0xFFFFFFFF),
    onHeroMuted = Color(0xFFB5CBC5),
    accentGlow = SoftMint,
    isDark = false,
)

private val DarkSemanticColors = SpendWiseSemanticColors(
    income = Color(0xFF34D399),
    incomeContainer = IncomeEmeraldDarkContainer,
    expense = Color(0xFFF28B88),
    expenseContainer = ExpenseCoralDarkContainer,
    warning = Color(0xFFF4B85B),
    warningContainer = WarningAmberDarkContainer,
    transfer = Color(0xFF9FB0B8),
    cardBorder = MidnightGreenBorder,
    heroStart = Color(0xFF1C3531),
    heroEnd = Color(0xFF122320),
    onHero = Color(0xFFF2FAF7),
    onHeroMuted = Color(0xFF9AB7AE),
    accentGlow = SoftMint,
    isDark = true,
)

val LocalSpendWiseColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = MidnightGreen,
    onPrimary = Color.White,
    primaryContainer = SoftMintMuted,
    onPrimaryContainer = MidnightGreen,
    secondary = SageSlate,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightTextPrimary,
    tertiary = SoftMint,
    onTertiary = MidnightGreen,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = Color(0xFFEAF0ED),
    error = ExpenseCoral,
    onError = Color.White,
    errorContainer = ExpenseCoralContainer,
    onErrorContainer = Color(0xFF6B1E1C),
)

private val DarkColorScheme = darkColorScheme(
    primary = SoftMint,
    onPrimary = MidnightGreenDeep,
    primaryContainer = SoftMintDeep,
    onPrimaryContainer = SoftMint,
    secondary = Color(0xFF8AA89F),
    onSecondary = MidnightGreenDeep,
    secondaryContainer = MidnightGreenCard,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = SoftMint,
    onTertiary = MidnightGreenDeep,
    background = MidnightGreenDeep,
    onBackground = DarkTextPrimary,
    surface = MidnightGreenSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = MidnightGreenCard,
    onSurfaceVariant = DarkTextSecondary,
    outline = MidnightGreenBorder,
    outlineVariant = Color(0xFF223330),
    error = Color(0xFFF28B88),
    onError = Color(0xFF421110),
    errorContainer = ExpenseCoralDarkContainer,
    onErrorContainer = Color(0xFFFFDAD8),
)

val SpendWiseShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun SpendWiseTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalSpendWiseColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SpendWiseTypography,
            shapes = SpendWiseShapes,
            content = content,
        )
    }
}

object SpendWiseThemeExtras {
    val colors: SpendWiseSemanticColors
        @Composable get() = LocalSpendWiseColors.current
}
