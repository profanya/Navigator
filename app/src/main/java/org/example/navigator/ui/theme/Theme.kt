package org.example.navigator.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightGreen = lightColorScheme(
    primary = Color(0xFF2E7D32),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB7E4B7),
    onPrimaryContainer = Color(0xFF002106),
    secondary = Color(0xFF4CAF50),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC8E6C9),
    onSecondaryContainer = Color(0xFF002106),
    tertiary = Color(0xFF00897B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFA7F0E0),
    onTertiaryContainer = Color(0xFF00201A),
    background = Color(0xFFF3FAF3),
    onBackground = Color(0xFF0A140A),
    surface = Color(0xFFF3FAF3),
    onSurface = Color(0xFF0A140A),
    surfaceVariant = Color(0xFFDDE5DD),
    onSurfaceVariant = Color(0xFF404840),
    outline = Color(0xFF707870)
)

private val DarkGreen = darkColorScheme(
    primary = Color(0xFF66BB6A),
    onPrimary = Color(0xFF002106),
    primaryContainer = Color(0xFF1B5E20),
    onPrimaryContainer = Color(0xFFB7E4B7),
    secondary = Color(0xFF81C784),
    onSecondary = Color(0xFF002106),
    secondaryContainer = Color(0xFF2E7D32),
    onSecondaryContainer = Color(0xFFC8E6C9),
    tertiary = Color(0xFF4DB6AC),
    onTertiary = Color(0xFF00201A),
    tertiaryContainer = Color(0xFF005044),
    onTertiaryContainer = Color(0xFFA7F0E0),
    background = Color(0xFF101410),
    onBackground = Color(0xFFE0E4E0),
    surface = Color(0xFF101410),
    onSurface = Color(0xFFE0E4E0),
    surfaceVariant = Color(0xFF404840),
    onSurfaceVariant = Color(0xFFC0C8C0),
    outline = Color(0xFF8A928A)
)

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun NavTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkGreen else LightGreen,
        shapes = ExpressiveShapes,
        content = content
    )
}
