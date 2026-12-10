package com.mukimov.salom.profile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Цвета QR: тёмный код на белом — так его читает любая камера. */
internal enum class ProfileQrStyle(val ink: Int, val paper: Int) {
    CLASSIC(0xFF111114.toInt(), 0xFFFFFFFF.toInt()),
}

internal object ProfileQr {
    const val EDGE = 720

    fun pixels(url: String, style: ProfileQrStyle = ProfileQrStyle.CLASSIC): IntArray {
        val modules = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, EDGE, EDGE,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 1))
        return IntArray(EDGE * EDGE) { index ->
            if (modules.get(index % EDGE, index / EDGE)) style.ink else style.paper
        }
    }

    fun bitmap(url: String): Bitmap =
        Bitmap.createBitmap(pixels(url), EDGE, EDGE, Bitmap.Config.ARGB_8888)
}

/**
 * Картинка 1080×1920 (9:16) для сохранения и сторис. Спокойный стиль:
 * светло-серый фон, белая карточка, имя, @username, QR и подпись SALOM.
 */
internal object ProfileShareCard {
    const val WIDTH = 1080
    const val HEIGHT = 1920
    private const val BACKGROUND = 0xFFF2F3F5.toInt()
    private const val INK = 0xFF111114.toInt()
    private const val MUTED = 0xFF8A8F98.toInt()
    private const val ACCENT = 0xFF2F7BF5.toInt()

    fun render(url: String, name: String, username: String?): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(BACKGROUND)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val card = RectF(120f, 380f, 960f, 1540f)
        paint.color = 0x0F000000
        canvas.drawRoundRect(RectF(card.left, card.top + 12f, card.right, card.bottom + 12f), 64f, 64f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawRoundRect(card, 64f, 64f, paint)

        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); text.color = INK; text.textSize = 60f
        while (text.textSize > 36f && text.measureText(name) > card.width() - 120f) text.textSize -= 2f
        canvas.drawText(ellipsize(name, text, card.width() - 120f), WIDTH / 2f, 520f, text)
        text.typeface = Typeface.DEFAULT; text.color = MUTED; text.textSize = 40f
        username?.let { canvas.drawText("@$it", WIDTH / 2f, 584f, text) }

        val qr = ProfileQr.bitmap(url)
        canvas.drawBitmap(qr, null, RectF(240f, 660f, 840f, 1260f), null)
        qr.recycle()

        text.textSize = 34f
        canvas.drawText("Наведи камеру, чтобы открыть профиль", WIDTH / 2f, 1360f, text)
        text.color = ACCENT; text.textSize = 34f
        canvas.drawText(url.removePrefix("https://"), WIDTH / 2f, 1430f, text)

        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); text.color = INK
        text.textSize = 40f; text.letterSpacing = .2f
        canvas.drawText("SALOM", WIDTH / 2f, 1760f, text)
        return bitmap
    }

    private fun ellipsize(value: String, paint: Paint, max: Float): String {
        if (paint.measureText(value) <= max) return value
        var end = value.length
        while (end > 1 && paint.measureText(value.take(end) + "…") > max) end--
        return value.take(end) + "…"
    }
}
