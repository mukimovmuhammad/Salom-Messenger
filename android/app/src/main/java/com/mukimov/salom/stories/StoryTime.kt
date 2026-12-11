package com.mukimov.salom.stories

/**
 * Сколько времени назад опубликована история:
 * до 3 минут — «недавно», потом «3 мин» … «59 мин», потом «1 ч» … «23 ч».
 */
internal fun storyAge(createdSeconds: Double, nowSeconds: Double): String {
    val seconds = (nowSeconds - createdSeconds).coerceAtLeast(0.0).toLong()
    return when {
        seconds < 180 -> "недавно"
        seconds < 3600 -> "${seconds / 60} мин"
        else -> "${(seconds / 3600).coerceAtMost(23)} ч"
    }
}
