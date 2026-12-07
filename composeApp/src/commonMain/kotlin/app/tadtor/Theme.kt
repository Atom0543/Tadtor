package app.tadtor

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import tadtor.composeapp.generated.resources.Res
import tadtor.composeapp.generated.resources.anuphan_bold
import tadtor.composeapp.generated.resources.anuphan_medium
import tadtor.composeapp.generated.resources.anuphan_regular
import tadtor.composeapp.generated.resources.anuphan_semibold

/** Dark editor palette: neutral greys with a faint cool tint so footage colours read true. */
object Palette {
    val ground = Color(0xFF111215)
    val panel = Color(0xFF191A1F)
    val raised = Color(0xFF22242A)
    val hover = Color(0xFF2B2D34)
    val line = Color(0xFF2F3139)
    val text = Color(0xFFECEDF0)
    val textDim = Color(0xFFA3A6B0)
    val textFaint = Color(0xFF8A8D97)
    val accent = Color(0xFF2EC4B0)
    val onAccent = Color(0xFF04201C)
    val danger = Color(0xFFF0605A)

    // One colour per project type, used for its tile, its thumbnail tint and its timeline clips.
    val video = Color(0xFF7D8CFF)
    val audio = Color(0xFFF2B53D)
    val image = Color(0xFFEE6F9F)
}

fun typeColor(type: Int): Color =
    if (type == TYPE_VIDEO) Palette.video else if (type == TYPE_AUDIO) Palette.audio else Palette.image

val LocalLang = compositionLocalOf { LANG_TH }

/** Inline bilingual text: tr("ตัด", "Cut"). Keeps each label next to the place it is used. */
@Composable
fun tr(th: String, en: String): String {
    val s = if (LocalLang.current == LANG_EN) en else th
    // a phone is tapped, not clicked
    return if (ON_ANDROID) s.replace("คลิก", "แตะ").replace("Click", "Tap").replace("click", "tap") else s
}

private val scheme: ColorScheme = darkColorScheme(
    primary = Palette.accent,
    onPrimary = Palette.onAccent,
    secondary = Palette.accent,
    background = Palette.ground,
    onBackground = Palette.text,
    surface = Palette.panel,
    onSurface = Palette.text,
    surfaceVariant = Palette.raised,
    onSurfaceVariant = Palette.textDim,
    surfaceContainer = Palette.panel,
    surfaceContainerHigh = Palette.raised,
    surfaceContainerHighest = Palette.hover,
    outline = Palette.line,
    outlineVariant = Palette.line,
    error = Palette.danger,
)

/** Anuphan (Cadson Demak, OFL): draws Thai and Latin as one family. */
@Composable
private fun anuphan(): FontFamily = FontFamily(
    Font(Res.font.anuphan_regular, FontWeight.Normal),
    Font(Res.font.anuphan_medium, FontWeight.Medium),
    Font(Res.font.anuphan_semibold, FontWeight.SemiBold),
    Font(Res.font.anuphan_bold, FontWeight.Bold),
)

@Composable
private fun typography(): Typography {
    val f = anuphan()
    return Typography(
        headlineSmall = TextStyle(fontFamily = f, fontSize = 24.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
        titleLarge = TextStyle(fontFamily = f, fontSize = 19.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontFamily = f, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = TextStyle(fontFamily = f, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontFamily = f, fontSize = 15.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontFamily = f, fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = TextStyle(fontFamily = f, fontSize = 12.5.sp, lineHeight = 19.sp),
        labelLarge = TextStyle(fontFamily = f, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
        labelMedium = TextStyle(fontFamily = f, fontSize = 12.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontFamily = f, fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
    )
}

@Composable
fun TadtorTheme(lang: Int, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLang provides lang) {
        MaterialTheme(colorScheme = scheme, typography = typography()) {
            CompositionLocalProvider(LocalContentColor provides Palette.text, content = content)
        }
    }
}
