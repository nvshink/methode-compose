package dev.methode.sample.android.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColors = lightColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF355CA8),
    onPrimary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFD8E2FF),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF001944),
    secondary = androidx.compose.ui.graphics.Color(0xFF565F71),
    onSecondary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFFDAE2F9),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF131C2B),
    tertiary = androidx.compose.ui.graphics.Color(0xFF705574),
    onTertiary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFFFAD8FC),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFF28132E),
    background = androidx.compose.ui.graphics.Color(0xFFF8F9FF),
    onBackground = androidx.compose.ui.graphics.Color(0xFF181C25),
    surface = androidx.compose.ui.graphics.Color(0xFFF8F9FF),
    onSurface = androidx.compose.ui.graphics.Color(0xFF181C25),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFFE0E2EC),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF434751),
    outline = androidx.compose.ui.graphics.Color(0xFF737781),
)

private val DarkColors = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFAFC6FF),
    onPrimary = androidx.compose.ui.graphics.Color(0xFF002D6D),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF17448F),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFD8E2FF),
    secondary = androidx.compose.ui.graphics.Color(0xFFBEC6DC),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF283141),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF3E4758),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFDAE2F9),
    tertiary = androidx.compose.ui.graphics.Color(0xFFDDBCE0),
    onTertiary = androidx.compose.ui.graphics.Color(0xFF3F2844),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFF573E5B),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFFFAD8FC),
    background = androidx.compose.ui.graphics.Color(0xFF10131B),
    onBackground = androidx.compose.ui.graphics.Color(0xFFE1E2EA),
    surface = androidx.compose.ui.graphics.Color(0xFF10131B),
    onSurface = androidx.compose.ui.graphics.Color(0xFFE1E2EA),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF434751),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFC4C6D0),
    outline = androidx.compose.ui.graphics.Color(0xFF8D919B),
)

@Composable
fun MethodeDemoTheme(
    content: @Composable () -> Unit,
) {
    val darkTheme = isSystemInDarkTheme()
    val context = LocalContext.current
    val view = LocalView.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && darkTheme -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !darkTheme -> dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = (context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
