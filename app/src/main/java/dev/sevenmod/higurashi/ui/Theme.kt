package dev.sevenmod.higurashi.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Scheme = darkColorScheme(
    primary = Color(0xFFE2606B),
    onPrimary = Color(0xFF1A0A0C),
    primaryContainer = Color(0xFF53161C),
    onPrimaryContainer = Color(0xFFFFDADC),
    secondary = Color(0xFF9FB2C8),
    onSecondary = Color(0xFF0E141B),
    secondaryContainer = Color(0xFF26323F),
    onSecondaryContainer = Color(0xFFDCE6F2),
    background = Color(0xFF0E0B10),
    onBackground = Color(0xFFEDE6E8),
    surface = Color(0xFF17131A),
    onSurface = Color(0xFFEDE6E8),
    surfaceVariant = Color(0xFF241E28),
    onSurfaceVariant = Color(0xFFCFC4CC),
    outline = Color(0xFF554C58),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF3A0A06)
)

private val Type = Typography(
    headlineSmall = TextStyle(fontSize = 25.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 15.sp),
    bodySmall = TextStyle(fontSize = 13.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun HigurashiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = Type, content = content)
}
