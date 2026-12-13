package com.mukimov.salom.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * ЕДИНСТВЕННОЕ место, где задаётся внешний вид SALOM.
 *
 * Правило: в экранах не пишем Color(0x…), .sp и «магические» .dp для радиусов/отступов.
 * Берём значения отсюда: SalomTheme.colors / SalomTheme.type / SalomRadius / SalomSpace.
 * Чтобы поменять стиль всего приложения — меняй этот файл и обновляй скриншоты
 * (gradlew :app:recordRoborazziDebug), затем смотри app/src/test/screenshots/.
 */

/** Базовая палитра. Фирменный акцент меняется здесь — в одном месте. */
object SalomPalette {
    /** Фирменный синий SALOM: светлая тема. */
    val Blue = Color(0xFF2F7BF5)
    /** Фирменный синий для тёмной темы (светлее, чтобы читался на тёмном). */
    val BlueLight = Color(0xFF6EA8FF)
    val Accent = Blue
    /** Фон аватара без фото (буквы рисуются цветом Ink). */
    val AvatarDefault = Color(0xFFD6E6FF)
    val Ink = Color(0xFF242424)
    val Soft = Color(0xFFF2F2F2)
    val Link = Color(0xFF4AA5E5)
    val ReadCheck = Color(0xFF38C878)
    val LocationIcon = Color(0xFF258A50)
}

/** Цвета мессенджера, которых нет в Material ColorScheme. */
@Immutable
data class SalomColors(
    val isDark: Boolean,
    val accent: Color,
    val onAccent: Color,
    val bubbleOut: Color,
    val onBubbleOut: Color,
    val bubbleIn: Color,
    val onBubbleIn: Color,
    val bubbleMeta: Color,
    val quoteBackground: Color,
    val quoteBarOut: Color,
    val quoteBarIn: Color,
    val readCheck: Color,
    val locationBackground: Color,
    val locationIcon: Color,
    val emojiMetaBackground: Color,
    val mediaMetaBackground: Color,
    val panel: Color,
    /** Фон карточек-групп (профиль, настройки): тёмно-серый на чёрном / белый на светлом. */
    val card: Color,
    val panelBorder: Color,
    val unreadBadge: Color,
    val onUnreadBadge: Color,
    val recording: Color,
    /** Опасное действие (выход, удаление): насыщенный красный, читается и на белом. */
    val danger: Color,
)

private val LightScheme = lightColorScheme(
    primary = SalomPalette.Blue, onPrimary = Color.White, primaryContainer = Color(0xFFDCEAFF),
    onPrimaryContainer = Color(0xFF0F2A52), background = SalomPalette.Soft, surface = Color(0xFFFCFCFC),
    surfaceVariant = Color(0xFFEAEAEA), onSurface = SalomPalette.Ink, onSurfaceVariant = Color(0xFF555555),
    secondary = Color(0xFF505050), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E3E3), onSecondaryContainer = SalomPalette.Ink,
    tertiary = Color(0xFF595959), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE6E6E6), onTertiaryContainer = SalomPalette.Ink,
    inversePrimary = SalomPalette.BlueLight, inverseSurface = Color(0xFF282828),
    inverseOnSurface = Color(0xFFF4F4F4), surfaceTint = SalomPalette.Blue,
    surfaceDim = Color(0xFFDADADA), surfaceBright = Color(0xFFFCFCFC),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F5F5),
    surfaceContainer = Color(0xFFF0F0F0), surfaceContainerHigh = Color(0xFFEAEAEA),
    surfaceContainerHighest = Color(0xFFE3E3E3),
    outline = Color(0xFF747474), outlineVariant = Color(0xFFD1D1D1),
)

private val DarkScheme = darkColorScheme(
    primary = SalomPalette.BlueLight, onPrimary = Color(0xFF0A1A33), primaryContainer = Color(0xFF244C8F),
    onPrimaryContainer = Color(0xFFEAF2FF), background = Color(0xFF0B0B0D),
    surface = Color(0xFF1C1C1F), surfaceVariant = Color(0xFF333333), onSurface = Color(0xFFF2F2F2),
    onSurfaceVariant = Color(0xFFC1C1C1),
    secondary = Color(0xFFD0D0D0), onSecondary = Color(0xFF252525),
    secondaryContainer = Color(0xFF363636), onSecondaryContainer = Color(0xFFF2F2F2),
    tertiary = Color(0xFFC0C0C0), onTertiary = Color(0xFF242424),
    tertiaryContainer = Color(0xFF393939), onTertiaryContainer = Color(0xFFF0F0F0),
    inversePrimary = SalomPalette.Blue, inverseSurface = Color(0xFFE7E7E7),
    inverseOnSurface = Color(0xFF262626), surfaceTint = SalomPalette.BlueLight,
    surfaceDim = Color(0xFF0B0B0D), surfaceBright = Color(0xFF393939),
    surfaceContainerLowest = Color(0xFF101010), surfaceContainerLow = Color(0xFF1D1D1D),
    surfaceContainer = Color(0xFF242424), surfaceContainerHigh = Color(0xFF2C2C2C),
    surfaceContainerHighest = Color(0xFF343434),
    outline = Color(0xFF737373), outlineVariant = Color(0xFF404040),
)

private fun salomColors(dark: Boolean, scheme: ColorScheme) = SalomColors(
    isDark = dark,
    accent = scheme.primary,
    onAccent = scheme.onPrimary,
    bubbleOut = scheme.primaryContainer,
    onBubbleOut = scheme.onPrimaryContainer,
    bubbleIn = scheme.surface.copy(alpha = .96f),
    onBubbleIn = scheme.onSurface,
    bubbleMeta = if (dark) Color(0xFFD3D3D3) else Color(0xFF71776B),
    quoteBackground = if (dark) Color.White.copy(alpha = .055f) else Color.Black.copy(alpha = .045f),
    quoteBarOut = scheme.primary,
    quoteBarIn = SalomPalette.Link,
    readCheck = SalomPalette.ReadCheck,
    locationBackground = if (dark) Color(0xFF314134) else Color(0xFFEAF4E5),
    locationIcon = SalomPalette.LocationIcon,
    emojiMetaBackground = if (dark) Color(0x30242424) else Color(0x20FFFFFF),
    mediaMetaBackground = Color.Black.copy(alpha = .78f),
    panel = if (dark) Color(0xFF161618) else Color.White,
    card = if (dark) Color(0xFF1C1C1F) else Color.White,
    panelBorder = if (dark) scheme.onSurface.copy(alpha = .15f) else scheme.outlineVariant.copy(alpha = .8f),
    unreadBadge = scheme.primary,
    onUnreadBadge = scheme.onPrimary,
    recording = if (dark) Color(0xFFF38E89) else Color(0xFFAF3934),
    danger = Color(0xFFE5393F),
)

/** Шкала текста. Новые размеры не придумываем — выбираем ближайший стиль отсюда. */
@Immutable
data class SalomType(
    val display: TextStyle = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.55).sp),
    val title: TextStyle = TextStyle(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    val subtitle: TextStyle = TextStyle(fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    val body: TextStyle = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
    val bodySmall: TextStyle = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    val label: TextStyle = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
    val caption: TextStyle = TextStyle(fontSize = 11.sp, lineHeight = 14.sp),
    val micro: TextStyle = TextStyle(fontSize = 10.sp, lineHeight = 12.sp),
    val meta: TextStyle = TextStyle(fontSize = 9.sp, lineHeight = 11.sp),
    val emoji: TextStyle = TextStyle(fontSize = 44.sp, lineHeight = 55.sp),
)

/** Радиусы скругления. */
object SalomRadius {
    val xs = 5.dp       // хвост пузыря, плитки альбома, цитата
    val sm = 8.dp       // плашки времени
    val md = 12.dp      // карточки внутри пузыря
    val lg = 16.dp      // кнопки, FAB
    val xl = 20.dp      // карточки настроек/профиля
    val xxl = 28.dp     // нижнее меню
    val bubble = 17.dp  // пузырь сообщения
}

/** Отступы. Шаг 2/4/8. */
object SalomSpace {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val bubbleH = 10.dp
    val bubbleV = 5.dp
}

object SalomShapes {
    fun bubble(mine: Boolean) = RoundedCornerShape(
        topStart = SalomRadius.bubble, topEnd = SalomRadius.bubble,
        bottomEnd = if (mine) SalomRadius.xs else SalomRadius.bubble,
        bottomStart = if (mine) SalomRadius.bubble else SalomRadius.xs,
    )
    val material = Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )
}

private val LocalSalomColors = staticCompositionLocalOf { salomColors(false, LightScheme) }
private val LocalSalomType = staticCompositionLocalOf { SalomType() }

/**
 * Тема SALOM. font и textScale — из «Оформления»: шрифт всего приложения и масштаб текста
 * (через fontScale, поэтому меняются все размеры в sp). Вложенная тема (экран звонка) по
 * умолчанию берёт шрифт внешней, а масштаб не умножает повторно.
 */
@Composable
fun SalomTheme(dark: Boolean, font: FontFamily? = LocalSalomFont.current, textScale: Float = 1f,
    content: @Composable () -> Unit) {
    val scheme = if (dark) DarkScheme else LightScheme
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalSalomColors provides salomColors(dark, scheme),
        LocalSalomType provides SalomType().withFont(font),
        LocalSalomFont provides font,
        LocalDensity provides Density(density.density, density.fontScale * textScale),
    ) {
        MaterialTheme(colorScheme = scheme, shapes = SalomShapes.material, typography = salomTypography(font), content = content)
    }
}

object SalomTheme {
    val colors: SalomColors @Composable @ReadOnlyComposable get() = LocalSalomColors.current
    val type: SalomType @Composable @ReadOnlyComposable get() = LocalSalomType.current
    val isDark: Boolean @Composable @ReadOnlyComposable get() = LocalSalomColors.current.isDark
}
