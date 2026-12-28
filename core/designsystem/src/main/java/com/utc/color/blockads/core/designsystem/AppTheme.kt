package com.utc.color.blockads.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.utc.color.blockads.core.common.ThemeMode
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.ColorSchemeMode
import io.github.suqi8.coui.kmp.theme.Colors
import io.github.suqi8.coui.kmp.theme.ThemeController
import io.github.suqi8.coui.kmp.theme.darkColorScheme
import io.github.suqi8.coui.kmp.theme.lightColorScheme

/** The brand's accent pair: [accent] is drawn on [deep], e.g. the selected segmented tab. */
@Immutable
internal data class BrandAccents(val accent: Color, val deep: Color)

internal val ProtectedAccents = BrandAccents(accent = Color(0xFFCCF66B), deep = Color(0xFF0B3D2E))
internal val UnprotectedAccents = BrandAccents(accent = Color(0xFFFF8A80), deep = Color(0xFF5C1414))
internal val LocalBrandAccents = staticCompositionLocalOf { ProtectedAccents }

/**
 * COUI theme in the app's colors. While [unprotected] the whole app turns red, whatever [mode] is,
 * so the red scheme also replaces Monet.
 */
@Composable
fun AppTheme(mode: ThemeMode, unprotected: Boolean = false, content: @Composable () -> Unit) {
    val controller = remember(mode, unprotected) {
        ThemeController(
            colorSchemeMode = when (mode) {
                ThemeMode.System -> ColorSchemeMode.System
                ThemeMode.Light -> ColorSchemeMode.Light
                ThemeMode.Dark -> ColorSchemeMode.Dark
                ThemeMode.Monet -> if (unprotected) ColorSchemeMode.System else ColorSchemeMode.MonetSystem
            },
            lightColors = if (unprotected) {
                lightScheme(Color(0xFFC62828), page = Color(0xFFF7F0F0))
            } else {
                lightScheme(Color(0xFF3D7418), page = Color(0xFFF2F4F1))
            },
            darkColors = if (unprotected) {
                darkScheme(UnprotectedAccents, page = Color(0xFF1B1314))
            } else {
                darkScheme(ProtectedAccents, page = Color(0xFF0D110E))
            },
        )
    }
    COUITheme(controller = controller) {
        val palette = COUITheme.colorScheme
        val accents = when {
            unprotected -> UnprotectedAccents
            mode == ThemeMode.Monet -> BrandAccents(accent = palette.onPrimary, deep = palette.primary)
            else -> ProtectedAccents
        }
        CompositionLocalProvider(LocalBrandAccents provides accents, content = content)
    }
}

@Composable
fun appUsesDarkColors(): Boolean = COUITheme.colorScheme.isDark

private fun lightScheme(primary: Color, page: Color): Colors = lightColorScheme(
    primary = primary,
    onPrimary = Color.White,
    error = Color(0xFFB3261E),
    secondary = primary.copy(alpha = 0.15f),
    primaryTextOnPopup = primary,
    focus = primary.copy(alpha = 0.12f),
    focusOutline = primary.copy(alpha = 0.4f),
    primaryText = primary,
    labelTheme = primary,
    link = primary,
    disable = primary.copy(alpha = 0.3f),
    containerTheme = primary,
    containerThemeHalftone = primary.copy(alpha = 0.15f),
    textColorHighlight = primary.copy(alpha = 0.2f),
    tips = primary,
    additional = primary,
    backgroundWithCard = page,
)

private fun darkScheme(accents: BrandAccents, page: Color): Colors = darkColorScheme(
    primary = accents.accent,
    onPrimary = accents.deep,
    error = Color(0xFFFFB4AB),
    disabledOnPrimaryButton = accents.deep.copy(alpha = 0.54f),
    secondary = accents.accent.copy(alpha = 0.2f),
    primaryTextOnPopup = accents.accent,
    focus = accents.accent.copy(alpha = 0.16f),
    focusOutline = accents.accent.copy(alpha = 0.4f),
    primaryText = accents.accent,
    labelTheme = accents.accent,
    link = accents.accent,
    disable = accents.accent.copy(alpha = 0.3f),
    containerTheme = accents.accent,
    containerThemeHalftone = accents.accent.copy(alpha = 0.2f),
    textColorHighlight = accents.accent.copy(alpha = 0.3f),
    tips = accents.accent,
    additional = accents.accent,
    backgroundWithCard = page,
)
