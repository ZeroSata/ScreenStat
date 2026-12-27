package local.screenstat.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Light = lightColorScheme(
    background = Color(0xFFF7F7FA), surface = Color.White,
    onSurface = Color(0xFF18181B), onBackground = Color(0xFF18181B),
    surfaceVariant = Color(0xFFEFEDF7), surfaceContainer = Color(0xFFEFEDF7),
    surfaceContainerHigh = Color.White, surfaceContainerLow = Color.White,
    surfaceContainerHighest = Color(0xFFEFEDF7),
    primary = Color(0xFF7C3AED), onPrimary = Color.White, secondary = Color(0xFF6D28D9),
    primaryContainer = Color(0xFFEDE5FF), onPrimaryContainer = Color(0xFF5922B5),
    secondaryContainer = Color(0xFFEDE5FF), onSecondaryContainer = Color(0xFF6D28D9),
    onSurfaceVariant = Color(0xFF646470), outline = Color(0xFF797883), outlineVariant = Color(0xFFE5E5EB)
)
private val Dark = darkColorScheme(
    background = Color(0xFF101014), surface = Color(0xFF19191F),
    onSurface = Color(0xFFF5F5F7), onBackground = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF23232B), surfaceContainer = Color(0xFF23232B),
    surfaceContainerHigh = Color(0xFF23232B), surfaceContainerLow = Color(0xFF19191F),
    surfaceContainerHighest = Color(0xFF23232B),
    primary = Color(0xFFA78BFA), onPrimary = Color(0xFF1E103C), secondary = Color(0xFFC4B5FD),
    primaryContainer = Color(0xFF382957), onPrimaryContainer = Color(0xFFD8CCFF),
    secondaryContainer = Color(0xFF382957), onSecondaryContainer = Color(0xFFC4B5FD),
    onSurfaceVariant = Color(0xFFA1A1AA), outline = Color(0xFF93929D), outlineVariant = Color(0xFF2A2A33)
)

private val Type = Typography(
    displaySmall = TextStyle(fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
    headlineSmall = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontFeatureSettings = "tnum", fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontFeatureSettings = "tnum", fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
)
private val Shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(24.dp))

internal enum class Category(val label: String, val light: Color, val dark: Color) {
    SOCIAL("Социальные сети", Light.primary, Dark.primary),
    CHAT("Общение", Color(0xFF0587B8), Color(0xFF63CEFA)),
    MEDIA("Видео и музыка", Color(0xFFDE5962), Color(0xFFFF8B8A)),
    GAMES("Игры", Color(0xFFD87515), Color(0xFFFFB05C)),
    WORK("Работа и учёба", Color(0xFF209268), Color(0xFF5FD5A8)),
    WEB("Браузеры", Color(0xFF3665DA), Color(0xFF81A7FF)),
    OTHER("Другое", Color(0xFF848495), Color(0xFFA1A1B2)),
    SHOPPING("Покупки", Color(0xFFBF397A), Color(0xFFFF93CC)),
    NAVIGATION("Навигация", Color(0xFF087F80), Color(0xFF49D7CB)),
    PHOTO("Фото и видео", Color(0xFF9B42C5), Color(0xFFE199FC)),
    SYSTEM("Системные", Color(0xFF4F657D), Color(0xFF92B6DA));

    val color: Color @Composable get() = if (isSystemInDarkTheme()) dark else light
}

@Composable
internal fun limitColor(fraction: Float): Color {
    val dark = isSystemInDarkTheme()
    return when {
        fraction >= 1 -> if (dark) Color(0xFFFF8287) else Color(0xFFC52A3B)
        fraction >= .9f -> if (dark) Color(0xFFFFAA61) else Color(0xFFC25409)
        fraction >= .7f -> if (dark) Color(0xFFFFDC58) else Color(0xFF997200)
        else -> colors.primary
    }
}

internal val colors: ColorScheme @Composable get() = MaterialTheme.colorScheme
internal val type: Typography @Composable get() = MaterialTheme.typography

@Composable
internal fun ScreenStatTheme(content: @Composable () -> Unit) {
    MaterialTheme(if (isSystemInDarkTheme()) Dark else Light, Shapes, Type, content)
}
