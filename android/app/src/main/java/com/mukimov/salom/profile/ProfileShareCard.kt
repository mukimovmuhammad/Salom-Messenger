package com.mukimov.salom.profile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Цвет карточки «Поделиться профилем»: градиент фона и цвет QR.
 * QR всегда тёмный на белом — так его читает любая камера.
 */
internal enum class ProfileQrStyle(val title: String, val ink: Int, val paper: Int, val top: Int, val bottom: Int) {
    BLUE("Синий", 0xFF0A2A66.toInt(), 0xFFFFFFFF.toInt(), 0xFF2F7BF5.toInt(), 0xFF0A2A66.toInt()),
    SUNSET("Закат", 0xFF5A1530.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF8A5B.toInt(), 0xFFD6336C.toInt()),
    MINT("Мята", 0xFF0E4A3C.toInt(), 0xFFFFFFFF.toInt(), 0xFF3DDC97.toInt(), 0xFF0E7C66.toInt()),
    NIGHT("Ночь", 0xFF111114.toInt(), 0xFFFFFFFF.toInt(), 0xFF3A3D5C.toInt(), 0xFF0B0B0D.toInt()),
    HONEY("Мёд", 0xFF4A3300.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFD54F.toInt(), 0xFFFF8F1C.toInt()),
}

/** Эмодзи, которыми можно украсить карточку. */
internal val profileShareEmojis = listOf("💙", "😎", "🔥", "🌸", "⭐", "🎧", "☕", "🚀")

internal object ProfileQr {
    const val EDGE = 720

    fun pixels(url: String, style: ProfileQrStyle): IntArray {
        val modules = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, EDGE, EDGE,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2))
        return IntArray(EDGE * EDGE) { index ->
            if (modules.get(index % EDGE, index / EDGE)) style.ink else style.paper
        }
    }
}

/** Картинка 1080×1920 (9:16): её видно на экране, её же сохраняем в галерею — для сторис. */
internal object ProfileShareCard {
    const val WIDTH = 1080
    const val HEIGHT = 1920

    /** Эмодзи по краям, вокруг белой карточки: x, y, размер, поворот. */
    private val scatter = listOf(
        floatArrayOf(110f, 300f, 96f, -14f), floatArrayOf(300f, 360f, 64f, 10f), floatArrayOf(560f, 330f, 76f, -6f),
        floatArrayOf(800f, 360f, 60f, 16f), floatArrayOf(985f, 290f, 100f, 12f), floatArrayOf(70f, 640f, 70f, 8f),
        floatArrayOf(1010f, 760f, 74f, -12f), floatArrayOf(60f, 1040f, 84f, -8f), floatArrayOf(1020f, 1180f, 66f, 14f),
        floatArrayOf(70f, 1420f, 64f, 18f), floatArrayOf(130f, 1700f, 104f, 10f), floatArrayOf(380f, 1660f, 66f, -16f),
        floatArrayOf(700f, 1700f, 80f, 8f), floatArrayOf(960f, 1660f, 96f, -10f), floatArrayOf(1010f, 1450f, 60f, 6f),
    )

    fun render(url: String, name: String, username: String?, style: ProfileQrStyle, emoji: String): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), style.top, style.bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), paint)
        paint.shader = null

        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        scatter.forEach { (x, y, size, rotation) ->
            text.textSize = size
            canvas.save(); canvas.rotate(rotation, x, y)
            canvas.drawText(emoji, x, y + size / 3, text)
            canvas.restore()
        }

        text.color = 0xFFFFFFFF.toInt(); text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        text.textSize = 58f; text.letterSpacing = .18f
        canvas.drawText("SALOM", WIDTH / 2f, 200f, text)
        text.letterSpacing = 0f

        // Белая карточка с QR, именем и @username.
        val panel = RectF(140f, 440f, 940f, 1540f)
        paint.color = 0x33000000
        canvas.drawRoundRect(RectF(panel.left, panel.top + 18f, panel.right, panel.bottom + 18f), 72f, 72f, paint)
        paint.color = style.paper
        canvas.drawRoundRect(panel, 72f, 72f, paint)
        val qr = Bitmap.createBitmap(ProfileQr.pixels(url, style), ProfileQr.EDGE, ProfileQr.EDGE, Bitmap.Config.ARGB_8888)
        canvas.drawBitmap(qr, null, RectF(220f, 560f, 860f, 1200f), null)
        qr.recycle()

        // Значок-эмодзи на краю карточки.
        paint.color = style.paper
        canvas.drawCircle(WIDTH / 2f, panel.top, 84f, paint)
        text.textSize = 96f
        canvas.drawText(emoji, WIDTH / 2f, panel.top + 34f, text)

        text.color = style.ink; text.textSize = 64f
        while (text.textSize > 36f && text.measureText(name) > panel.width() - 96f) text.textSize -= 2f
        canvas.drawText(ellipsize(name, text, panel.width() - 96f), WIDTH / 2f, 1300f, text)
        text.typeface = Typeface.DEFAULT; text.textSize = 44f; text.color = (style.ink and 0x00FFFFFF) or 0xA0000000.toInt()
        username?.let { canvas.drawText("@$it", WIDTH / 2f, 1372f, text) }
        text.textSize = 34f
        canvas.drawText("Наведи камеру, чтобы написать мне", WIDTH / 2f, 1460f, text)

        text.color = 0xE6FFFFFF.toInt(); text.textSize = 38f
        canvas.drawText(url.removePrefix("https://"), WIDTH / 2f, 1830f, text)
        return bitmap
    }

    private fun ellipsize(value: String, paint: Paint, max: Float): String {
        if (paint.measureText(value) <= max) return value
        var end = value.length
        while (end > 1 && paint.measureText(value.take(end) + "…") > max) end--
        return value.take(end) + "…"
    }
}
