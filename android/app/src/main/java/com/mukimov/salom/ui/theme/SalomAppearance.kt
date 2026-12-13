package com.mukimov.salom.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

/** Шрифт приложения: id хранится в настройках, family — то, чем рисуем. */
data class AppFont(val id: String, val name: String, val family: FontFamily)

/** Шрифты для «Оформления». Все работают без интернета и умеют кириллицу. */
object SalomFonts {
    val all: List<AppFont> = listOf(
        AppFont("system", "Системный", FontFamily.Default),
        AppFont("serif", "Serif", FontFamily.Serif),
        AppFont("monospace", "Monospace", FontFamily.Monospace),
    ) + BundledFonts.all

    fun byId(id: String?): AppFont = all.firstOrNull { it.id == id } ?: all.first()
}

/** Размер текста: шаги −2 (очень мелкий) … 0 (обычный) … +2 (очень крупный). */
object SalomTextSize {
    val steps = listOf(-2, -1, 0, 1, 2)
    fun scale(step: Int): Float = when (step) { -2 -> .8f; -1 -> .9f; 1 -> 1.15f; 2 -> 1.3f; else -> 1f }
    fun label(step: Int): String = when (step) {
        -2 -> "Очень мелкий"; -1 -> "Мелкий"; 1 -> "Крупный"; 2 -> "Очень крупный"; else -> "Обычный"
    }
    fun title(step: Int): String = if (step > 0) "+$step" else step.toString().replace('-', '−')
}

/** Тема: «yes» — тёмная, «no» — светлая, «system» — как в Android. Ключ «dark» остался прежним. */
object SalomThemeMode {
    const val DARK = "yes"
    const val LIGHT = "no"
    const val SYSTEM = "system"
}

internal val LocalSalomFont = staticCompositionLocalOf<FontFamily?> { null }

internal fun TextStyle.withFont(font: FontFamily?) = if (font == null) this else copy(fontFamily = font)

internal fun SalomType.withFont(font: FontFamily?): SalomType = if (font == null) this else SalomType(
    display.withFont(font), title.withFont(font), subtitle.withFont(font), body.withFont(font),
    bodySmall.withFont(font), label.withFont(font), caption.withFont(font), micro.withFont(font),
    meta.withFont(font), emoji,
)

internal fun salomTypography(font: FontFamily?): Typography {
    val base = Typography()
    if (font == null) return base
    return Typography(
        displayLarge = base.displayLarge.withFont(font), displayMedium = base.displayMedium.withFont(font),
        displaySmall = base.displaySmall.withFont(font), headlineLarge = base.headlineLarge.withFont(font),
        headlineMedium = base.headlineMedium.withFont(font), headlineSmall = base.headlineSmall.withFont(font),
        titleLarge = base.titleLarge.withFont(font), titleMedium = base.titleMedium.withFont(font),
        titleSmall = base.titleSmall.withFont(font), bodyLarge = base.bodyLarge.withFont(font),
        bodyMedium = base.bodyMedium.withFont(font), bodySmall = base.bodySmall.withFont(font),
        labelLarge = base.labelLarge.withFont(font), labelMedium = base.labelMedium.withFont(font),
        labelSmall = base.labelSmall.withFont(font),
    )
}
