package com.yunke.ainote.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

/** 主题模式：跟随系统 / 浅色 / 深色。对齐 4 号 AppSettings.themeMode。 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 字体档位：小 / 默认 / 大 / 特大。 */
enum class FontScale(val label: String, val factor: Float) {
    SMALL("小", 0.85f),
    DEFAULT("默认", 1.0f),
    LARGE("大", 1.15f),
    EXTRA("特大", 1.3f);

    companion object {
        fun fromName(name: String?): FontScale =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** 字体族：无衬线（系统默认）/ 衬线 / 等宽。 */
enum class FontFamilyChoice(val label: String, val family: FontFamily) {
    SANS("无衬线", FontFamily.Default),
    SERIF("衬线", FontFamily.Serif),
    MONO("等宽", FontFamily.Monospace);

    companion object {
        fun fromName(name: String?): FontFamilyChoice =
            entries.firstOrNull { it.name == name } ?: SANS
    }
}

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    secondary = BrandCyan,
    onSecondary = Color(0xFF06222E),
    tertiary = BrandDanger,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    error = BrandDanger,
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF0A1230),
    secondary = BrandCyan,
    onSecondary = Color(0xFF06222E),
    tertiary = BrandDanger,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    error = Color(0xFFFF7A86),
)

/** 圆角对齐旧包 26：卡片大圆角，次级控件中等圆角。 */
private val YunKeShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
)

@Composable
fun YunKeTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    fontScale: FontScale = FontScale.DEFAULT,
    fontFamily: FontFamilyChoice = FontFamilyChoice.SANS,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val fontFamilyChoice = fontFamily.family
    val typography = MaterialTheme.typography.run {
        fun androidx.compose.ui.text.TextStyle.copyScale(): androidx.compose.ui.text.TextStyle =
            copy(fontFamily = fontFamilyChoice, fontSize = fontSize * fontScale.factor)
        copy(
            bodyLarge = bodyLarge.copyScale(),
            bodyMedium = bodyMedium.copyScale(),
            bodySmall = bodySmall.copyScale(),
            titleMedium = titleMedium.copyScale(),
            titleSmall = titleSmall.copyScale(),
            labelLarge = labelLarge.copyScale(),
            labelSmall = labelSmall.copyScale(),
        )
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        shapes = YunKeShapes,
        typography = typography,
        content = content,
    )
}
