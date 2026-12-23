package com.risala.app.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import com.risala.app.R
import com.risala.app.core.Lang
import com.risala.app.data.Settings
import com.risala.app.data.Store

val PlexArabic = FontFamily(
    Font(R.font.ibmplexsansarabic_regular, FontWeight.Normal), Font(R.font.ibmplexsansarabic_medium, FontWeight.Medium),
    Font(R.font.ibmplexsansarabic_semibold, FontWeight.SemiBold), Font(R.font.ibmplexsansarabic_bold, FontWeight.Bold),
)
/** Display face for titles and big numbers. */
val Amiri = FontFamily(Font(R.font.amiri_regular, FontWeight.Normal), Font(R.font.amiri_bold, FontWeight.Bold))

val LocalLang = compositionLocalOf { Lang(true) }
val LocalSettings = compositionLocalOf { Settings() }
val LocalStore = staticCompositionLocalOf<Store> { error("no store") }

// The exact colours of the calendar app's design (docs/design/tokens.json there).
private val Light = lightColorScheme(
    primary = Color(0xFF0E7C66), onPrimary = Color.White, primaryContainer = Color(0xFFD3EEE4), onPrimaryContainer = Color(0xFF05382D),
    secondary = Color(0xFF0E7C66), secondaryContainer = Color(0xFFD3EEE4), onSecondaryContainer = Color(0xFF05382D),
    outline = Color(0xFF7A847F), outlineVariant = Color(0xFFE2E5DD), surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7F6F1),
    surfaceContainer = Color(0xFFEFF1EA), surfaceContainerHigh = Color(0xFFEFF1EA), surfaceContainerHighest = Color(0xFFE4E8E0),
    background = Color(0xFFF7F6F1), onBackground = Color(0xFF17201C), surface = Color(0xFFF7F6F1), onSurface = Color(0xFF17201C),
    surfaceVariant = Color(0xFFEFF1EA), onSurfaceVariant = Color(0xFF58635D), error = Color(0xFFB3261E),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF5FD0B4), onPrimary = Color(0xFF04281F), primaryContainer = Color(0xFF174D40), onPrimaryContainer = Color(0xFFC4F3E4),
    secondary = Color(0xFF5FD0B4), secondaryContainer = Color(0xFF174D40), onSecondaryContainer = Color(0xFFC4F3E4),
    outline = Color(0xFF8A948F), outlineVariant = Color(0xFF2A3430), surfaceContainerLowest = Color(0xFF161C19), surfaceContainerLow = Color(0xFF121816),
    surfaceContainer = Color(0xFF161C19), surfaceContainerHigh = Color(0xFF1E2622), surfaceContainerHighest = Color(0xFF2A3430),
    background = Color(0xFF0E1311), onBackground = Color(0xFFE9EFEB), surface = Color(0xFF0E1311), onSurface = Color(0xFFE9EFEB),
    surfaceVariant = Color(0xFF1E2622), onSurfaceVariant = Color(0xFFA3B0A9), error = Color(0xFFF28B82),
)

private fun Typography.plex() = Typography(
    displayLarge.copy(fontFamily = PlexArabic), displayMedium.copy(fontFamily = PlexArabic), displaySmall.copy(fontFamily = PlexArabic),
    headlineLarge.copy(fontFamily = PlexArabic), headlineMedium.copy(fontFamily = PlexArabic), headlineSmall.copy(fontFamily = PlexArabic),
    titleLarge.copy(fontFamily = PlexArabic), titleMedium.copy(fontFamily = PlexArabic), titleSmall.copy(fontFamily = PlexArabic),
    bodyLarge.copy(fontFamily = PlexArabic), bodyMedium.copy(fontFamily = PlexArabic), bodySmall.copy(fontFamily = PlexArabic),
    labelLarge.copy(fontFamily = PlexArabic), labelMedium.copy(fontFamily = PlexArabic), labelSmall.copy(fontFamily = PlexArabic),
)

fun Context.activity(): ComponentActivity? { var c: Context? = this; while (c is ContextWrapper) { if (c is ComponentActivity) return c; c = c.baseContext }; return null }

@Composable
fun RisalaTheme(store: Store, s: Settings, content: @Composable () -> Unit) {
    val dark = when (s.theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val scheme: ColorScheme = if (dark) Dark else Light
    val ctx = LocalContext.current
    SideEffect {
        val clear = android.graphics.Color.TRANSPARENT
        ctx.activity()?.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear),
            navigationBarStyle = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear),
        )
    }
    CompositionLocalProvider(
        LocalLang provides s.lang, LocalSettings provides s, LocalStore provides store,
        LocalLayoutDirection provides if (s.arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) { MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography.plex(), content = content) }
}
